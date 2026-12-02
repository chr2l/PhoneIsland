package com.maitre.island.overlay

import android.accessibilityservice.AccessibilityService
import android.Manifest
import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.RemoteInput
import android.os.Bundle
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import kotlin.math.hypot
import android.view.ViewConfiguration
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import com.maitre.island.ADJUST_MAX_DP
import com.maitre.island.Prefs
import com.maitre.island.demo.IslandDemo
import com.maitre.island.live.CallAudio
import com.maitre.island.live.LiveActivity
import com.maitre.island.live.LiveKind
import com.maitre.island.live.LiveFeature
import com.maitre.island.live.LiveReader
import com.maitre.island.live.LiveRepository
import com.maitre.island.live.LiveTap
import com.maitre.island.live.SystemEvents
import com.maitre.island.media.MediaRepository
import com.maitre.island.messages.IncomingMessage
import com.maitre.island.messages.MessageRepository
import com.maitre.island.messages.MessageTap
import com.maitre.island.ui.Island
import com.maitre.island.ui.IslandMode
import com.maitre.island.ui.IslandTheme
import com.maitre.island.ui.EXPANDED_WINDOW_H_DP
import com.maitre.island.ui.EXPANDED_WINDOW_W_DP
import com.maitre.island.ui.PILL_PADDING_DP
import com.maitre.island.ui.BUBBLE_GAP_DP
import com.maitre.island.ui.pillSlots
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Cœur de l'appli : un service d'accessibilité qui dessine l'île par-dessus tout
 * (TYPE_ACCESSIBILITY_OVERLAY, y compris sur la zone caméra).
 *
 * Position : centrée automatiquement sur la caméra (voir CameraSpot), puis retouchée par
 * l'utilisateur (curseurs dans l'appli, ou appui long + glisser sur la pilule).
 */
class IslandService : AccessibilityService() {

    private val scope = MainScope()
    private lateinit var wm: WindowManager

    private var islandView: ComposeView? = null
    private var islandOwner: OverlayLifecycleOwner? = null
    private lateinit var islandParams: LayoutParams

    private val mode = MutableStateFlow(IslandMode.Collapsed)

    /** Plusieurs activités en même temps : celle choisie en glissant sur la pilule (null = la plus importante). */
    private val selectedSlot = MutableStateFlow<String?>(null)
    private val slotDir = MutableStateFlow(1)

    /** Appli ouverte à l'écran (lue par le service d'accessibilité). */
    private val foregroundPkg = MutableStateFlow<String?>(null)
    private var keyboards = emptySet<String>()
    private var systemEvents: SystemEvents? = null

    /**
     * Petite fenêtre invisible posée sur la pilule repliée : elle reçoit la touche et le glisser.
     * La grande fenêtre (dessin) ne change JAMAIS de taille : plus de clignotement, et l'île
     * s'ouvre symétriquement depuis la caméra. Repliée, la grande fenêtre laisse passer les touches.
     */
    private var touchView: View? = null
    private var probeView: View? = null
    private lateinit var touchParams: LayoutParams
    private var hidden = false

    /** Le temps d'un geste qui range la bannière système, l'île laisse passer les touches. */
    private var passing = false
    private lateinit var headsUp: HeadsUpHider

    /** Hauteur à laisser libre en haut de l'île ouverte pour ne pas cacher le texte sous la caméra. */
    private val cameraClearDp = MutableStateFlow(28f)

    /** Largeur (px) de la zone tactile de la pilule seule ; au-delà, c'est la bulle. */
    private var pillTouchW = 0f
    private val bubbleShown = MutableStateFlow(false)

    private var dragDx = 0f
    private var dragDy = 0f

    /** Une appli a masqué la barre d'état (vidéo, photo en plein écran, jeu…). */
    private val statusBarHidden = MutableStateFlow(false)
    private val landscape = MutableStateFlow(false)

    override fun onServiceConnected() {
        com.maitre.island.crash.CrashLog.serviceStarted(this)
        Prefs.load(this)
        wm = getSystemService(WindowManager::class.java)
        showIsland()
        headsUp = HeadsUpHider(this, scope) { on ->
            passing = on
            applyTouchability()
        }
        scope.launch { Prefs.adjust.collect { placeIsland() } }
        // La hauteur et la largeur de la pilule changent son centre et sa zone tactile : on la recentre sur la caméra.
        scope.launch { Prefs.style.map { it.pillHeightDp to it.wideWidthDp }.distinctUntilChanged().drop(1).collect { placeIsland() } }
        watchTouchability()
        watchFullscreen()
        watchMessages()
        watchLive()
        watchSlots()
        watchForeground()
        watchBubble()
        scope.launch {
            while (true) {
                delay(60_000)
                LiveRepository.tick()
            }
        }
        systemEvents = SystemEvents(this).also { it.start() }
        watchScreen()
    }

    /** Écran éteint : animations en pause et île repliée, pour ne pas user la batterie pour rien. */
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (mode.value != IslandMode.Collapsed && LiveRepository.current.value?.ringing != true) mode.value = IslandMode.Collapsed
                    islandOwner?.pause()
                }
                Intent.ACTION_SCREEN_ON -> islandOwner?.resume()
            }
        }
    }

    private fun watchScreen() {
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this, screenReceiver, filter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /** Une appli passe au premier plan : on retient laquelle (claviers, volet des notifications et l'île elle-même exceptés). */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" || pkg in keyboards) return
        // Notre propre fenêtre flottante ne compte pas ; l'écran de réglages de l'appli, si.
        if (pkg == packageName && event.className?.startsWith("com.maitre.island.ui") != true) return
        foregroundPkg.value = pkg
    }

    /** Appli à cacher de la pilule (null si le réglage est coupé). */
    private fun hiddenPkg() = foregroundPkg.value.takeIf { Prefs.hideForeground.value }
    override fun onInterrupt() = Unit

    /** Rotation, changement de résolution… : on recalcule la position de la caméra. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        landscape.value = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (::islandParams.isInitialized) placeIsland()
    }

    override fun onDestroy() {
        com.maitre.island.crash.CrashLog.serviceStopped(this)
        scope.cancel()
        systemEvents?.stop()
        runCatching { unregisterReceiver(screenReceiver) }
        islandView?.let { wm.removeView(it) }
        touchView?.let { wm.removeView(it) }
        probeView?.let { runCatching { wm.removeView(it) } }
        islandOwner?.destroy()
        islandView = null
        super.onDestroy()
    }

    // ---------- Île ----------

    private fun showIsland() {
        islandParams = LayoutParams(
            0,
            0,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCHABLE or // repliée : les touches traversent
                LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Position absolue (x, y depuis le coin haut gauche) : rien ne dépend de la taille du contenu.
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(this).apply {
            setContent {
                val m by mode.collectAsState()
                val media by MediaRepository.state.collectAsState()
                val msg by MessageRepository.current.collectAsState()
                val adjust by Prefs.adjust.collectAsState()
                val lives by LiveRepository.list.collectAsState()
                val selected by selectedSlot.collectAsState()
                val dir by slotDir.collectAsState()
                val swipeOn by Prefs.swipeSwitch.collectAsState()
                val fg by foregroundPkg.collectAsState()
                val hideFg by Prefs.hideForeground.collectAsState()
                val slots = pillSlots(lives, media, selected.takeIf { swipeOn }, dir, fg.takeIf { hideFg })
                val live = slots.live
                val alert by LiveRepository.alert.collectAsState()
                val camClear by cameraClearDp.collectAsState()
                val editing by Prefs.editing.collectAsState()
                val style by Prefs.style.collectAsState()
                val bubbleOn by Prefs.bubble.collectAsState()
                val expanded = m != IslandMode.Collapsed
                IslandTheme {
                  // La fenêtre est plus grande que l'île : l'île est centrée en haut,
                  // et toucher la zone vide autour la referme.
                  Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(expanded) {
                            if (expanded) detectTapGestures { mode.value = IslandMode.Collapsed }
                        },
                    contentAlignment = Alignment.TopCenter,
                  ) {
                    Island(
                        mode = m,
                        media = media,
                        message = msg,
                        scale = adjust.scale,
                        onOpenMessage = ::openMessage,
                        onModeChange = ::changeMode,
                        onOpenApp = ::openApp,
                        onDrag = ::dragBy,
                        onDragEnd = ::endDrag,
                        live = live,
                        alert = alert,
                        onLiveTap = ::onLiveTap,
                        cameraClearDp = camClear,
                        highlight = editing,
                        onMessageTap = ::onMessageTap,
                        style = style,
                        slots = slots,
                        showDots = swipeOn,
                        showBubble = bubbleOn,
                    )
                  }
                }
            }
            // Toucher en dehors de l'île = la refermer.
            setOnTouchListener { _, ev ->
                if (ev.action == MotionEvent.ACTION_OUTSIDE) mode.value = IslandMode.Collapsed
                false
            }
        }
        owner.attach(view)
        touchParams = LayoutParams(
            0,
            0,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        val touch = View(this).apply { setOnTouchListener(PillTouch()) }
        placeIsland(apply = false)
        wm.addView(view, islandParams)
        wm.addView(touch, touchParams)
        islandView = view
        islandOwner = owner
        touchView = touch
        addFullscreenProbe()
    }

    /**
     * Détecteur de plein écran : une fenêtre invisible de 1 pixel de large, toute la hauteur,
     * qui se place SOUS la barre d'état quand elle est visible. Si son haut touche le bord
     * de l'écran, c'est que la barre d'état a disparu (vidéo, jeu…).
     * (L'ancienne méthode lisait la barre d'état depuis la fenêtre de l'île elle-même :
     * sur le téléphone, elle disait « cachée » en permanence.)
     */
    private fun addFullscreenProbe() {
        val params = LayoutParams(
            1,
            LayoutParams.MATCH_PARENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            fitInsetsTypes = WindowInsets.Type.statusBars()
            isFitInsetsIgnoringVisibility = false
        }
        var sawBar = false
        val loc = IntArray(2)
        val probe = View(this)
        probe.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            v.getLocationOnScreen(loc)
            if (loc[1] > 0) sawBar = true
            // Sécurité : tant qu'on n'a jamais vu la barre d'état, on ne cache rien.
            statusBarHidden.value = sawBar && loc[1] <= 0
        }
        runCatching { wm.addView(probe, params) }.onSuccess { probeView = probe }
    }

    /**
     * Touche courte = ouvrir l'appli (gestes iPhone) ou la grande vue.
     * Appui long (vibration) puis lâcher = grande vue ; appui long puis glisser = déplacer l'île.
     * Glisser vite à gauche / à droite (sans appui long) = passer à l'activité suivante / précédente.
     */
    private inner class PillTouch : View.OnTouchListener {
        private var startX = 0f
        private var startY = 0f
        private var dragging = false
        private var moved = false
        private var cancelled = false
        private var swiped = false
        private var inBubble = false
        private var longPress: Runnable? = null

        override fun onTouch(v: View, ev: MotionEvent): Boolean {
            val slop = ViewConfiguration.get(v.context).scaledTouchSlop
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = ev.rawX
                    startY = ev.rawY
                    dragging = false
                    moved = false
                    cancelled = false
                    swiped = false
                    inBubble = bubbleShown.value && ev.x > pillTouchW
                    longPress = Runnable {
                        dragging = true
                        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }.also { v.postDelayed(it, ViewConfiguration.getLongPressTimeout().toLong()) }
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - startX
                    val dy = ev.rawY - startY
                    if (dragging) {
                        if (!moved && hypot(dx, dy) > slop) moved = true
                        if (moved) dragBy(dx, dy)
                    } else {
                        if (hypot(dx, dy) > slop) {
                            cancelled = true
                            longPress?.let(v::removeCallbacks)
                        }
                        // Un seul changement par geste, et seulement si le doigt va surtout de côté.
                        val far = SWIPE_DP * resources.displayMetrics.density
                        if (!swiped && abs(dx) > far && abs(dx) > abs(dy) * 1.2f && switchSlot(if (dx < 0) 1 else -1)) {
                            swiped = true
                            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    longPress?.let(v::removeCallbacks)
                    val up = ev.actionMasked == MotionEvent.ACTION_UP
                    when {
                        dragging && moved -> endDrag()
                        inBubble && dragging -> if (up) onBubble(expand = true)
                        inBubble && !cancelled && up -> onBubble(expand = !Prefs.iphoneGestures.value)
                        dragging -> if (up) expandPill()
                        !cancelled && up -> onPillTap()
                    }
                    dragging = false
                }
            }
            return true
        }
    }

    /** Touche courte : gestes iPhone = ouvrir l'appli de ce qui est affiché ; sinon la grande vue. */
    private fun onPillTap() {
        if (Prefs.iphoneGestures.value && openFromPill()) return
        expandPill()
    }

    /** Ouvre l'appli de ce que montre la pilule. Faux s'il vaut mieux ouvrir la grande vue (appel qui sonne). */
    private fun openFromPill(): Boolean {
        MessageRepository.current.value?.let { openMessage(it); return true }
        val s = currentSlots()
        s.live?.let { live ->
            if (live.ringing) return false
            onLiveTap(live, LiveTap.Open)
            return true
        }
        if (s.showsMedia) MediaRepository.state.value?.packageName?.let { openApp(it); return true }
        return false
    }

    /** La petite bulle (activité suivante) : ouvrir son appli, ou la passer dans la pilule et ouvrir sa grande vue. */
    private fun onBubble(expand: Boolean) {
        val s = currentSlots()
        if (s.count < 2) return
        if (!expand) {
            val next = s.next
            when {
                next != null -> onLiveTap(next, LiveTap.Open)
                s.nextIsMedia -> MediaRepository.state.value?.packageName?.let(::openApp)
            }
            return
        }
        slotDir.value = 1
        selectedSlot.value = s.nextKey
        expandPill()
    }

    private fun expandPill() {
        val s = currentSlots()
        mode.value = when {
            MessageRepository.current.value != null -> IslandMode.Message
            s.live != null -> IslandMode.Live
            s.showsMedia -> IslandMode.Media
            else -> return
        }
    }

    // ---------- Plusieurs activités : glisser de l'une à l'autre ----------

    private fun currentSlots() = pillSlots(
        LiveRepository.list.value,
        MediaRepository.state.value,
        selectedSlot.value.takeIf { Prefs.swipeSwitch.value },
        hiddenPkg = hiddenPkg(),
    )

    /** Passe à la page suivante (step = 1) ou précédente (-1), en boucle. Faux s'il n'y a qu'une activité. */
    private fun switchSlot(step: Int): Boolean {
        if (!Prefs.swipeSwitch.value) return false
        val s = currentSlots()
        if (s.count < 2 || s.live?.ringing == true) return false
        slotDir.value = step
        selectedSlot.value = s.keys[(s.index + step).mod(s.count)]
        return true
    }

    /**
     * On entre dans une appli : son message affiché disparaît, et si son activité ou sa musique
     * était ouverte dans l'île, l'île se replie (elle reviendra dans la pilule en sortant de l'appli).
     */
    private fun watchForeground() {
        keyboards = runCatching {
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
        scope.launch {
            combine(foregroundPkg, Prefs.hideForeground) { pkg, on -> pkg.takeIf { on } }
                .distinctUntilChanged()
                .collect { pkg ->
                    if (pkg == null) return@collect
                    MessageRepository.current.value?.let { if (it.packageName == pkg) MessageRepository.dismiss(it.id) }
                    val shown = when (mode.value) {
                        IslandMode.Live -> LiveRepository.list.value.any { it.packageName == pkg && !it.ringing }
                        IslandMode.Media -> MediaRepository.state.value?.packageName == pkg
                        else -> false
                    }
                    if (shown) mode.value = IslandMode.Collapsed
                }
        }
    }

    /** La bulle apparaît ou disparaît : on agrandit ou réduit la zone tactile. */
    private fun watchBubble() {
        scope.launch {
            combine(LiveRepository.list, MediaRepository.state, foregroundPkg, Prefs.bubble) { _, _, _, on ->
                on && currentSlots().count > 1
            }.distinctUntilChanged().collect {
                bubbleShown.value = it
                placeIsland()
            }
        }
    }

    /** Une nouvelle activité arrive : on revient à la plus importante (le choix fait en glissant est oublié). */
    private fun watchSlots() {
        scope.launch {
            var known = emptySet<String>()
            LiveRepository.list.collect { list ->
                val keys = list.map { it.key }.toSet()
                if ((keys - known).isNotEmpty()) {
                    slotDir.value = 1
                    selectedSlot.value = null
                }
                known = keys
            }
        }
    }

    /**
     * Centre la pilule sur la caméra, puis ajoute la retouche de l'utilisateur.
     *
     * La fenêtre a une taille FIXE (petite quand l'île est repliée, grande quand elle est ouverte) :
     * l'animation se fait à l'intérieur, sans redimensionner la fenêtre à chaque image
     * (c'est ce qui faisait clignoter l'île et la décalait sur le côté).
     */
    private fun placeIsland(apply: Boolean = true) {
        val spot = CameraSpot.find(this)
        val adj = Prefs.adjust.value
        val d = resources.displayMetrics.density
        val ph = Prefs.style.value.pillHeightDp.toFloat()
        // Grande fenêtre de dessin : taille fixe, assez grande pour le plus grand panneau.
        val w = EXPANDED_WINDOW_W_DP * adj.scale * d
        val h = EXPANDED_WINDOW_H_DP * adj.scale * d
        islandParams.width = w.roundToInt()
        islandParams.height = h.roundToInt()
        // Centre de la pilule (repliée) depuis le haut de notre fenêtre.
        val pillCenter = (PILL_PADDING_DP + ph / 2f * adj.scale) * d
        islandParams.x = (spot.centerX - w / 2f + adj.xDp * d + dragDx).roundToInt()
        islandParams.y = (spot.centerY - pillCenter + adj.yDp * d + dragDy).roundToInt()
        // Zone tactile = la pilule repliée (largeur max), centrée au même endroit.
        val tw = (Prefs.style.value.wideWidthDp * adj.scale + 2 * PILL_PADDING_DP) * d
        val th = (ph * adj.scale + 2 * PILL_PADDING_DP) * d
        pillTouchW = tw
        // Bulle de la deuxième activité : la zone tactile s'allonge vers la droite pour la couvrir.
        val extra = if (bubbleShown.value) (BUBBLE_GAP_DP + ph) * adj.scale * d else 0f
        touchParams.width = (tw + extra).roundToInt()
        touchParams.height = th.roundToInt()
        touchParams.x = (spot.centerX - tw / 2f + adj.xDp * d + dragDx).roundToInt()
        touchParams.y = islandParams.y
        // Île ouverte : le contenu commence sous le trou de la caméra (+ 4 dp de marge).
        // Bas du trou, en dp depuis le haut de l'île (si l'île a été descendue, la caméra est plus haut).
        val holeBottom = ph / 2f * adj.scale - adj.yDp + spot.holeHeight / 2f / d
        cameraClearDp.value = (holeBottom + 4f).coerceIn(ph * adj.scale * 0.6f, 80f)
        if (apply) refreshLayout()
    }

    /**
     * Ouverte : la grande fenêtre reçoit les touches (boutons du panneau) et la petite s'efface.
     * Repliée : l'inverse. Seuls les drapeaux changent, jamais la taille : pas de clignotement.
     */
    private fun watchTouchability() {
        scope.launch { mode.collect { applyTouchability() } }
    }

    private fun applyTouchability() {
        val expanded = mode.value != IslandMode.Collapsed
        islandParams.flags = islandParams.flags.withFlag(LayoutParams.FLAG_NOT_TOUCHABLE, hidden || passing || !expanded)
        touchParams.flags = touchParams.flags.withFlag(LayoutParams.FLAG_NOT_TOUCHABLE, hidden || passing || expanded)
        refreshLayout()
    }

    private fun Int.withFlag(flag: Int, on: Boolean) = if (on) this or flag else this and flag.inv()

    /** Appui long + glisser sur la pilule : dx/dy = déplacement total du doigt depuis le début. */
    private fun dragBy(dx: Float, dy: Float) {
        dragDx = dx
        dragDy = dy
        placeIsland()
    }

    /** Doigt levé : on garde la nouvelle position. */
    private fun endDrag() {
        val density = resources.displayMetrics.density
        val adj = Prefs.adjust.value
        val moved = adj.copy(
            xDp = (adj.xDp + dragDx / density).roundToInt().coerceIn(-ADJUST_MAX_DP, ADJUST_MAX_DP),
            yDp = (adj.yDp + dragDy / density).roundToInt().coerceIn(-ADJUST_MAX_DP, ADJUST_MAX_DP),
        )
        dragDx = 0f
        dragDy = 0f
        Prefs.setAdjust(this, moved)
        placeIsland()
    }

    /** Vidéo ou média en plein écran (ou téléphone en paysage) : l'île se cache. */
    private fun watchFullscreen() {
        landscape.value = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        scope.launch {
            combine(statusBarHidden, landscape, Prefs.hideInFullscreen) { hidden, land, on -> on && (hidden || land) }
                .distinctUntilChanged()
                .collect { hide ->
                    if (hide) mode.value = IslandMode.Collapsed
                    hidden = hide
                    islandView?.visibility = if (hide) View.INVISIBLE else View.VISIBLE
                    // Cachée : les touches passent à travers, vers la vidéo.
                    applyTouchability()
                }
        }
    }

    private fun refreshLayout() {
        islandView?.let { wm.updateViewLayout(it, islandParams) }
        touchView?.let { wm.updateViewLayout(it, touchParams) }
    }

    // ---------- Messages ----------

    /** Un message arrive : l'île s'élargit quelques secondes. */
    private fun watchMessages() {
        var hideJob: Job? = null
        scope.launch {
            MessageRepository.current.collect { msg ->
                hideJob?.cancel()
                if (msg == null) {
                    if (mode.value == IslandMode.Message) mode.value = IslandMode.Collapsed
                    return@collect
                }
                if (LiveRepository.current.value?.ringing == true) return@collect // un appel sonne : priorité
                if (msg.packageName == hiddenPkg()) { // déjà dans l'appli : inutile de répéter le message
                    MessageRepository.dismiss(msg.id)
                    return@collect
                }
                mode.value = IslandMode.Message
                if (msg.vibrate) vibrate()
                hideSystemBanner(msg.sender, msg.text)
                hideJob = launch {
                    // Avec des actions rapides, on laisse 3 secondes de plus pour toucher.
                    delay(msg.showMs + if (msg.quickReply != null || msg.actions.isNotEmpty() || msg.otp != null) 3000L else 0L)
                    if (mode.value == IslandMode.Message) mode.value = IslandMode.Collapsed
                    MessageRepository.dismiss(msg.id)
                }
            }
        }
    }

    /** L'île montre une notification : la bannière d'Android ferait doublon, on la range (réglage dans l'onglet Île). */
    private fun hideSystemBanner(vararg texts: String) {
        if (Prefs.hideHeadsUp.value && !hidden) headsUp.hide(texts.toList())
    }

    private fun openMessage(msg: IncomingMessage) {
        MessageRepository.dismiss(msg.id)
        mode.value = IslandMode.Collapsed
        if (!msg.tapOpens) return
        val pi = msg.open
        if (pi == null) {
            openApp(msg.packageName)
            return
        }
        if (!sendPending(pi)) openApp(msg.packageName)
    }

    /** Réponse en un geste ou bouton (J'aime, Archiver…) sous l'aperçu d'un message. */
    private fun onMessageTap(msg: IncomingMessage, tap: MessageTap) {
        when (tap) {
            is MessageTap.Reply -> msg.quickReply?.let { qr ->
                // Comme si on tapait le texte dans le champ « Répondre » de la notification.
                val fill = Intent()
                val results = Bundle().apply { qr.inputs.forEach { putCharSequence(it.resultKey, tap.text) } }
                RemoteInput.addResultsToIntent(qr.inputs, fill, results)
                RemoteInput.setResultsSource(fill, RemoteInput.SOURCE_CHOICE)
                sendPending(qr.intent, fill)
            }
            is MessageTap.Action -> sendPending(tap.action.intent)
            is MessageTap.CopyCode -> copyCode(tap.code)
        }
        MessageRepository.dismiss(msg.id)
        mode.value = IslandMode.Collapsed
    }

    /** Copie le code de vérification, marqué « sensible » pour qu'Android ne l'affiche pas en clair. */
    private fun copyCode(code: String) = runCatching {
        val clip = android.content.ClipData.newPlainText("Code", code)
        clip.description.extras = android.os.PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
        vibrate() // Android affiche lui-même « Copié » en bas de l'écran.
    }

    /** Lance l'action d'une notification (ouvrir, décrocher…), même depuis l'arrière-plan. */
    private fun sendPending(pi: PendingIntent?, fillIn: Intent? = null): Boolean {
        if (pi == null) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                pi.send(this, 0, fillIn, null, null, null, opts.toBundle())
            } else {
                pi.send(this, 0, fillIn)
            }
        }.isSuccess
    }

    // ---------- Appels, minuteurs, Maps… et alertes (charge, écouteurs, silencieux) ----------

    private fun watchLive() {
        // Un appel ou une alarme sonne : l'île s'ouvre toute seule. Fini ou décroché : elle se replie.
        scope.launch {
            var wasRinging = false
            // Réponse d'IA prête, commande drive prête : l'île s'ouvre quelques secondes, une seule fois.
            var lastPop = ""
            var popJob: Job? = null
            LiveRepository.current.collect { live ->
                val ringing = live?.ringing == true
                val autoOpen = live != null && live.packageName != hiddenPkg() &&
                    LiveReader.featureOf(live).autoOpen(this@IslandService)
                val popId = if (live?.pop == true) "${live.key}|${live.title}|${live.text}" else null
                when {
                    ringing && autoOpen -> {
                        if (!wasRinging) hideSystemBanner(live!!.title, live.text)
                        mode.value = IslandMode.Live
                    }
                    popId != null && popId != lastPop && autoOpen && mode.value == IslandMode.Collapsed -> {
                        lastPop = popId
                        mode.value = IslandMode.Live
                        hideSystemBanner(live!!.title, live.text)
                        popJob?.cancel()
                        popJob = launch {
                            delay(MESSAGE_SHOW_MS)
                            if (mode.value == IslandMode.Live) mode.value = IslandMode.Collapsed
                        }
                    }
                    mode.value == IslandMode.Live && (live == null || wasRinging) -> mode.value = IslandMode.Collapsed
                }
                wasRinging = ringing
            }
        }
        // Alertes : quelques secondes, sans couper un appel ni un message affiché.
        var hideJob: Job? = null
        scope.launch {
            LiveRepository.alert.collect { alert ->
                if (alert == null) {
                    if (mode.value == IslandMode.Alert) mode.value = IslandMode.Collapsed
                    return@collect
                }
                if (hideJob?.isActive == true && mode.value == IslandMode.Alert) return@collect // simple mise à jour
                if (mode.value != IslandMode.Collapsed && mode.value != IslandMode.Alert) return@collect
                mode.value = IslandMode.Alert
                hideJob = launch {
                    delay(LiveFeature.of(alert.kind).alertMs(this@IslandService).toLong())
                    if (mode.value == IslandMode.Alert) mode.value = IslandMode.Collapsed
                    LiveRepository.dismissAlert(alert.id)
                }
            }
        }
    }

    /** Toucher la pilule : pour Maps, Uber… on peut choisir d'ouvrir l'appli directement. */
    private fun changeMode(m: IslandMode) {
        if (m == IslandMode.Live) {
            val live = currentSlots().live
            if (live != null && !live.ringing && LiveReader.featureOf(live).tapOpensApp(this)) {
                onLiveTap(live, LiveTap.Open)
                return
            }
        }
        mode.value = m
    }

    @Suppress("DEPRECATION")
    private fun vibrate() = runCatching {
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    }

    private fun onLiveTap(live: LiveActivity, tap: LiveTap) {
        // Activité de test (bouton « Tester ») : les boutons la ferment simplement.
        if (IslandDemo.isDemo(live.key) && tap != LiveTap.Open) {
            LiveRepository.remove(live.key)
            mode.value = IslandMode.Collapsed
            return
        }
        when (tap) {
            LiveTap.Open -> {
                mode.value = IslandMode.Collapsed
                if (!sendPending(live.open)) openApp(live.packageName)
            }
            LiveTap.Answer -> if (!sendPending(live.answer)) telecom { it.acceptRingingCall() }
            LiveTap.Dismiss -> {
                LiveRepository.remove(live.key)
                mode.value = IslandMode.Collapsed
            }
            LiveTap.Mute -> if (sendPending(live.mute)) CallAudio.flipMute() else CallAudio.toggleMute(this)
            LiveTap.Speaker -> if (sendPending(live.speaker)) CallAudio.flipSpeaker() else CallAudio.toggleSpeaker(this)
            LiveTap.Decline -> {
                if (!sendPending(live.decline)) telecom { it.endCall() }
                mode.value = IslandMode.Collapsed
            }
            is LiveTap.Action -> {
                tap.action.run?.let { r -> runCatching { r() } } ?: sendPending(tap.action.intent)
                if (live.kind == LiveKind.Alarm) mode.value = IslandMode.Collapsed
            }
        }
    }

    /** Secours si l'appli Téléphone ne donne pas ses boutons : demande l'autorisation « Appels ». */
    @Suppress("DEPRECATION", "MissingPermission")
    private fun telecom(block: (TelecomManager) -> Unit) {
        if (checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return
        runCatching { block(getSystemService(TelecomManager::class.java)) }
    }

    // ---------- Utilitaires ----------

    private fun openApp(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let(::startActivity)
        mode.value = IslandMode.Collapsed
    }

    private companion object {
        const val MESSAGE_SHOW_MS = 6000L
        /** Distance à parcourir de côté pour changer d'activité. */
        const val SWIPE_DP = 28f
    }
}
