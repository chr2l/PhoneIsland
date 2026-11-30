package com.maitre.island.overlay

import android.accessibilityservice.AccessibilityService
import android.Manifest
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.os.Build
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.ComposeView
import com.maitre.island.ADJUST_MAX_DP
import com.maitre.island.Prefs
import com.maitre.island.live.LiveActivity
import com.maitre.island.live.LiveKind
import com.maitre.island.live.LiveRepository
import com.maitre.island.live.LiveTap
import com.maitre.island.live.SystemEvents
import com.maitre.island.media.MediaRepository
import com.maitre.island.messages.IncomingMessage
import com.maitre.island.messages.MessageRepository
import com.maitre.island.ui.Island
import com.maitre.island.ui.IslandMode
import com.maitre.island.ui.IslandTheme
import com.maitre.island.ui.PILL_HEIGHT_DP
import com.maitre.island.ui.PILL_PADDING_DP
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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
    private var systemEvents: SystemEvents? = null

    /** Déplacement en cours avec le doigt (pixels), pas encore enregistré. */
    private var dragDx = 0f
    private var dragDy = 0f

    override fun onServiceConnected() {
        Prefs.load(this)
        wm = getSystemService(WindowManager::class.java)
        showIsland()
        scope.launch { Prefs.adjust.collect { placeIsland() } }
        watchMessages()
        watchLive()
        systemEvents = SystemEvents(this).also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    /** Rotation, changement de résolution… : on recalcule la position de la caméra. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::islandParams.isInitialized) placeIsland()
    }

    override fun onDestroy() {
        scope.cancel()
        systemEvents?.stop()
        islandView?.let { wm.removeView(it) }
        islandOwner?.destroy()
        islandView = null
        super.onDestroy()
    }

    // ---------- Île ----------

    private fun showIsland() {
        islandParams = LayoutParams(
            LayoutParams.WRAP_CONTENT,
            LayoutParams.WRAP_CONTENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(this).apply {
            setContent {
                val m by mode.collectAsState()
                val media by MediaRepository.state.collectAsState()
                val msg by MessageRepository.current.collectAsState()
                val adjust by Prefs.adjust.collectAsState()
                val live by LiveRepository.current.collectAsState()
                val alert by LiveRepository.alert.collectAsState()
                IslandTheme {
                    Island(
                        mode = m,
                        media = media,
                        message = msg,
                        scale = adjust.scale,
                        onOpenMessage = ::openMessage,
                        onModeChange = { mode.value = it },
                        onOpenApp = ::openApp,
                        onDrag = ::dragBy,
                        onDragEnd = ::endDrag,
                        live = live,
                        alert = alert,
                        onLiveTap = ::onLiveTap,
                    )
                }
            }
            // Toucher en dehors de l'île = la refermer.
            setOnTouchListener { _, ev ->
                if (ev.action == MotionEvent.ACTION_OUTSIDE) mode.value = IslandMode.Collapsed
                false
            }
        }
        owner.attach(view)
        placeIsland(apply = false)
        wm.addView(view, islandParams)
        islandView = view
        islandOwner = owner
    }

    /**
     * Centre la pilule sur la caméra, puis ajoute la retouche de l'utilisateur.
     * La fenêtre est centrée horizontalement : x = écart par rapport au milieu de l'écran.
     */
    private fun placeIsland(apply: Boolean = true) {
        val spot = CameraSpot.find(this)
        val adj = Prefs.adjust.value
        val density = resources.displayMetrics.density
        // Centre de la pilule (repliée) depuis le haut de notre fenêtre.
        val pillCenter = (PILL_PADDING_DP + PILL_HEIGHT_DP / 2f * adj.scale) * density
        islandParams.x = (spot.centerX - spot.screenWidth / 2f + adj.xDp * density + dragDx).roundToInt()
        islandParams.y = (spot.centerY - pillCenter + adj.yDp * density + dragDy).roundToInt()
        if (apply) refreshLayout()
    }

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

    private fun refreshLayout() {
        islandView?.let { wm.updateViewLayout(it, islandParams) }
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
                mode.value = IslandMode.Message
                hideJob = launch {
                    delay(MESSAGE_SHOW_MS)
                    if (mode.value == IslandMode.Message) mode.value = IslandMode.Collapsed
                    MessageRepository.dismiss(msg.id)
                }
            }
        }
    }

    private fun openMessage(msg: IncomingMessage) {
        MessageRepository.dismiss(msg.id)
        mode.value = IslandMode.Collapsed
        val pi = msg.open
        if (pi == null) {
            openApp(msg.packageName)
            return
        }
        if (!sendPending(pi)) openApp(msg.packageName)
    }

    /** Lance l'action d'une notification (ouvrir, décrocher…), même depuis l'arrière-plan. */
    private fun sendPending(pi: PendingIntent?): Boolean {
        if (pi == null) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                pi.send(this, 0, null, null, null, null, opts.toBundle())
            } else {
                pi.send()
            }
        }.isSuccess
    }

    // ---------- Appels, minuteurs, Maps… et alertes (charge, écouteurs, silencieux) ----------

    private fun watchLive() {
        // Un appel ou une alarme sonne : l'île s'ouvre toute seule. Fini ou décroché : elle se replie.
        scope.launch {
            var wasRinging = false
            LiveRepository.current.collect { live ->
                val ringing = live?.ringing == true
                when {
                    ringing -> mode.value = IslandMode.Live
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
                    delay(ALERT_SHOW_MS)
                    if (mode.value == IslandMode.Alert) mode.value = IslandMode.Collapsed
                    LiveRepository.dismissAlert(alert.id)
                }
            }
        }
    }

    private fun onLiveTap(live: LiveActivity, tap: LiveTap) {
        when (tap) {
            LiveTap.Open -> {
                mode.value = IslandMode.Collapsed
                if (!sendPending(live.open)) openApp(live.packageName)
            }
            LiveTap.Answer -> if (!sendPending(live.answer)) telecom { it.acceptRingingCall() }
            LiveTap.Decline -> {
                if (!sendPending(live.decline)) telecom { it.endCall() }
                mode.value = IslandMode.Collapsed
            }
            is LiveTap.Action -> {
                sendPending(tap.action.intent)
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
        const val ALERT_SHOW_MS = 3500L
    }
}
