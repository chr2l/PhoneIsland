package com.maitre.island.overlay

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.os.Build
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.ComposeView
import com.maitre.island.Prefs
import com.maitre.island.clauwn.ClaudeAppShare
import com.maitre.island.clauwn.ClaudeClient
import com.maitre.island.clauwn.ClauWnState
import com.maitre.island.media.MediaRepository
import com.maitre.island.messages.IncomingMessage
import com.maitre.island.messages.MessageRepository
import com.maitre.island.ui.Island
import com.maitre.island.ui.IslandMode
import com.maitre.island.ui.IslandTheme
import com.maitre.island.ui.SelectionScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Cœur de l'appli : un service d'accessibilité qui
 *  - dessine l'île par-dessus tout (TYPE_ACCESSIBILITY_OVERLAY, y compris sur la zone caméra),
 *  - prend des captures d'écran sans la popup MediaProjection (takeScreenshot, API 30+),
 *  - lit le texte affiché à l'écran pour donner du contexte à ClauWn.
 */
class IslandService : AccessibilityService() {

    private val scope = MainScope()
    private lateinit var wm: WindowManager

    private var islandView: ComposeView? = null
    private var islandOwner: OverlayLifecycleOwner? = null
    private lateinit var islandParams: LayoutParams

    private var selectionView: ComposeView? = null
    private var selectionOwner: OverlayLifecycleOwner? = null

    private val mode = MutableStateFlow(IslandMode.Collapsed)
    private val clauwn = MutableStateFlow<ClauWnState>(ClauWnState.Idle)
    private var job: Job? = null

    override fun onServiceConnected() {
        Prefs.load(this)
        wm = getSystemService(WindowManager::class.java)
        showIsland()
        scope.launch {
            Prefs.offsetDp.collect { dp ->
                islandParams.y = dp.dpToPx()
                refreshLayout()
            }
        }
        // Le clavier ne peut s'ouvrir que si la fenêtre est focusable : seulement en mode ClauWn.
        scope.launch { mode.collect { setFocusable(it == IslandMode.ClauWn) } }
        watchMessages()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        removeSelection()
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
            y = Prefs.offsetDp.value.dpToPx()
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(this).apply {
            setContent {
                val m by mode.collectAsState()
                val media by MediaRepository.state.collectAsState()
                val c by clauwn.collectAsState()
                val msg by MessageRepository.current.collectAsState()
                IslandTheme {
                    Island(
                        mode = m,
                        media = media,
                        clauwn = c,
                        message = msg,
                        onOpenMessage = ::openMessage,
                        onModeChange = { mode.value = it },
                        onCapture = ::capture,
                        onResetClauWn = { clauwn.value = ClauWnState.Idle },
                        onCopy = ::copy,
                        onOpenApp = ::openApp,
                    )
                }
            }
            // Toucher en dehors de l'île = la refermer (sauf pendant une requête).
            setOnTouchListener { _, ev ->
                if (ev.action == MotionEvent.ACTION_OUTSIDE && clauwn.value !is ClauWnState.Loading) {
                    mode.value = IslandMode.Collapsed
                }
                false
            }
        }
        owner.attach(view)
        wm.addView(view, islandParams)
        islandView = view
        islandOwner = owner
    }

    private fun setFocusable(focusable: Boolean) {
        islandParams.flags = if (focusable) {
            islandParams.flags and LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            islandParams.flags or LayoutParams.FLAG_NOT_FOCUSABLE
        }
        refreshLayout()
    }

    private fun refreshLayout() {
        islandView?.let { wm.updateViewLayout(it, islandParams) }
    }

    // ---------- Messages ----------

    /** Un message arrive : l'île s'élargit quelques secondes, sauf si tu utilises ClauWn. */
    private fun watchMessages() {
        var hideJob: Job? = null
        scope.launch {
            MessageRepository.current.collect { msg ->
                hideJob?.cancel()
                if (msg == null) {
                    if (mode.value == IslandMode.Message) mode.value = IslandMode.Collapsed
                    return@collect
                }
                if (mode.value == IslandMode.ClauWn || clauwn.value is ClauWnState.Loading) return@collect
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
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                pi.send(this, 0, null, null, null, null, opts.toBundle())
            } else {
                pi.send()
            }
        }.onFailure { openApp(msg.packageName) }
    }

    // ---------- ClauWn ----------

    private fun capture(region: Boolean, prompt: String) {
        job?.cancel()
        job = scope.launch {
            clauwn.value = ClauWnState.Loading("Capture…")
            mode.value = IslandMode.Collapsed
            islandView?.visibility = View.INVISIBLE
            delay(350) // le temps que le clavier et l'île disparaissent de l'image
            val shot = runCatching { screenshot() }
            islandView?.visibility = View.VISIBLE
            val bmp = shot.getOrElse {
                clauwn.value = ClauWnState.Error("Capture impossible : ${it.message}")
                mode.value = IslandMode.ClauWn
                return@launch
            }
            if (region) showSelection(bmp, prompt) else send(prompt, bmp, collectScreenText())
        }
    }

    private suspend fun send(prompt: String, image: Bitmap, screenText: String?) {
        // Sans clé API : on passe par l'appli Claude (abonnement normal).
        if (Prefs.apiKey(this).isBlank()) {
            clauwn.value = ClauWnState.Idle
            mode.value = IslandMode.Collapsed
            try {
                ClaudeAppShare.share(this, image, prompt)
                Toast.makeText(this, "Consigne copiée : colle-la dans Claude si besoin", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                clauwn.value = ClauWnState.Error("Envoi à l'appli Claude impossible : ${e.message}")
                mode.value = IslandMode.ClauWn
            }
            return
        }
        clauwn.value = ClauWnState.Loading("ClauWn réfléchit…")
        mode.value = IslandMode.ClauWn
        clauwn.value = try {
            ClauWnState.Answer(
                ClaudeClient.ask(Prefs.apiKey(this), Prefs.model(this), prompt, image, screenText)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ClauWnState.Error(e.message ?: e.toString())
        }
    }

    private suspend fun screenshot(): Bitmap = suspendCancellableCoroutine { cont ->
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val buffer = result.hardwareBuffer
                val bmp = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                    ?.copy(Bitmap.Config.ARGB_8888, false)
                buffer.close()
                if (bmp != null) cont.resume(bmp)
                else cont.resumeWithException(IllegalStateException("image vide"))
            }

            override fun onFailure(errorCode: Int) {
                cont.resumeWithException(IllegalStateException("code $errorCode"))
            }
        })
    }

    /** Texte visible dans les applis (pas dans nos propres overlays). */
    private fun collectScreenText(limit: Int = 4000): String {
        val sb = StringBuilder()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || sb.length > limit) return
            val t = node.text ?: node.contentDescription
            if (!t.isNullOrBlank()) sb.append(t).append('\n')
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.forEach { walk(it.root) }
        return sb.take(limit).toString()
    }

    // ---------- Sélection d'une zone ----------

    private fun showSelection(shot: Bitmap, prompt: String) {
        clauwn.value = ClauWnState.Loading("Sélectionne une zone…")
        val params = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT,
            LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }

        val owner = OverlayLifecycleOwner()
        val view = ComposeView(this).apply {
            setContent {
                IslandTheme {
                    SelectionScreen(
                        shot = shot,
                        onCancel = {
                            removeSelection()
                            clauwn.value = ClauWnState.Idle
                        },
                        onFullScreen = {
                            removeSelection()
                            job = scope.launch { send(prompt, shot, collectScreenText()) }
                        },
                        onConfirm = { r: Rect ->
                            removeSelection()
                            val crop = Bitmap.createBitmap(shot, r.left, r.top, r.width(), r.height())
                            job = scope.launch { send(prompt, crop, null) }
                        },
                    )
                }
            }
        }
        owner.attach(view)
        wm.addView(view, params)
        selectionView = view
        selectionOwner = owner
    }

    private fun removeSelection() {
        selectionView?.let { wm.removeView(it) }
        selectionOwner?.destroy()
        selectionView = null
        selectionOwner = null
    }

    // ---------- Utilitaires ----------

    private fun copy(text: String) {
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("ClauWn", text))
        Toast.makeText(this, "Copié", Toast.LENGTH_SHORT).show()
    }

    private fun openApp(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let(::startActivity)
        mode.value = IslandMode.Collapsed
    }

    private companion object {
        const val MESSAGE_SHOW_MS = 6000L
    }

    private fun Int.dpToPx(): Int = (this * resources.displayMetrics.density).toInt()
}
