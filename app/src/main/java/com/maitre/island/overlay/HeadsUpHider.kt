package com.maitre.island.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Range la bannière de notification d'Android (« heads-up ») quand l'île montre déjà la même chose.
 *
 * Android ne laisse pas une appli bloquer la bannière d'une autre appli. On fait donc comme le doigt :
 * on retrouve la bannière à l'écran (service d'accessibilité) et on la glisse vers le haut.
 * Glissée vers le haut, elle disparaît mais la notification reste dans le volet.
 */
class HeadsUpHider(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
    /** Laisser passer les touches à travers l'île pendant le geste (true), puis revenir à la normale. */
    private val passThrough: (Boolean) -> Unit,
) {
    private var job: Job? = null

    /** Cherche pendant ~2,5 s une bannière contenant l'un de ces textes, puis la range. */
    fun hide(texts: List<String>) {
        val needles = texts.map { it.trim().take(24) }.filter { it.length >= 2 }
        if (needles.isEmpty()) return
        job?.cancel()
        job = scope.launch {
            repeat(20) {
                val banner = findBanner(needles)
                if (banner != null) {
                    swipeUp(banner)
                    return@launch
                }
                delay(125)
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    private fun findBanner(needles: List<String>): Rect? {
        val screen = service.resources.displayMetrics
        val maxH = screen.heightPixels * 0.35f
        val windows = runCatching { service.windows }.getOrNull() ?: return null
        for (w in windows) {
            val root = runCatching { w.root }.getOrNull() ?: continue
            if (root.packageName?.toString() != SYSTEM_UI) continue
            for (needle in needles) {
                val hits = runCatching { root.findAccessibilityNodeInfosByText(needle) }.getOrNull().orEmpty()
                for (hit in hits) {
                    val r = Rect().also { hit.getBoundsInScreen(it) }
                    if (r.isEmpty || r.top > maxH || !hit.isVisibleToUser) continue
                    // Les petites icônes de la barre d'état portent aussi le titre : trop basses, on les ignore.
                    val banner = bannerAround(hit, maxH) ?: continue
                    if (banner.height() < screen.heightPixels * 0.05f) continue
                    return banner
                }
            }
        }
        return null
    }

    /** Remonte jusqu'au plus grand bloc qui tient encore en haut de l'écran : la bannière entière. */
    private fun bannerAround(node: AccessibilityNodeInfo, maxH: Float): Rect? {
        var best: Rect? = null
        var cur: AccessibilityNodeInfo? = node
        repeat(12) {
            val n = cur ?: return best
            val r = Rect().also { n.getBoundsInScreen(it) }
            if (r.isEmpty || r.height() > maxH || r.bottom > maxH * 1.2f) return best
            best = r
            cur = n.parent
        }
        return best
    }

    private fun swipeUp(r: Rect) {
        val x = r.exactCenterX()
        val fromY = r.exactCenterY()
        val toY = (r.top - r.height()).coerceAtLeast(0).toFloat()
        val path = Path().apply { moveTo(x, fromY); lineTo(x, toY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, SWIPE_MS))
            .build()
        // L'île est posée par-dessus la bannière : le temps du geste, elle laisse passer le « doigt ».
        passThrough(true)
        val done = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = passThrough(false)
            override fun onCancelled(gestureDescription: GestureDescription?) = passThrough(false)
        }
        val sent = runCatching { service.dispatchGesture(gesture, done, null) }.getOrDefault(false)
        if (!sent) passThrough(false)
    }

    private companion object {
        const val SYSTEM_UI = "com.android.systemui"
        const val SWIPE_MS = 120L
    }
}
