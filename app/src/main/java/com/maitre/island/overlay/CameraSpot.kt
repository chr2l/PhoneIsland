package com.maitre.island.overlay

import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display

/**
 * Où est la caméra frontale ?
 *
 * 1. Android connaît l'encoche de chaque téléphone (DisplayCutout) : on prend son centre.
 *    Ça marche sur n'importe quel modèle, y compris le Nothing Phone (3a) Pro.
 * 2. Si le téléphone ne déclare rien (ou en paysage) : milieu de la barre d'état.
 */
data class CameraSpot(
    /** Centre de la caméra en pixels, coordonnées de l'écran. */
    val centerX: Int,
    val centerY: Int,
    /** Largeur de l'écran en pixels (orientation actuelle). */
    val screenWidth: Int,
    /** Taille du trou de la caméra en pixels (0 si inconnue). */
    val holeWidth: Int,
    val holeHeight: Int,
    /** true si la position vient vraiment de l'encoche déclarée par le téléphone. */
    val detected: Boolean,
    /** Encoche telle que déclarée par Android (pour le diagnostic dans l'appli). */
    val raw: String = "",
) {
    companion object {
        fun find(c: Context): CameraSpot {
            val display = c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val size = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(size)

            val top = runCatching { display.cutout?.boundingRectTop }.getOrNull()
            if (top != null && !top.isEmpty) {
                // Caméra presque au milieu (cas du Nothing et de la plupart des téléphones) :
                // on centre exactement sur l'écran, l'encoche déclarée n'est pas toujours précise.
                val cx = if (kotlin.math.abs(top.exactCenterX() - size.x / 2f) < size.x * 0.12f) size.x / 2 else top.centerX()
                return CameraSpot(cx, top.centerY(), size.x, top.width(), top.height(), detected = true, raw = top.toShortString())
            }
            return CameraSpot(size.x / 2, statusBarHeight(c) / 2, size.x, 0, 0, detected = false)
        }

        private fun statusBarHeight(c: Context): Int {
            val id = c.resources.getIdentifier("status_bar_height", "dimen", "android")
            return if (id > 0) c.resources.getDimensionPixelSize(id) else (24 * c.resources.displayMetrics.density).toInt()
        }

        /** Nom du téléphone, pour l'écran de réglages (ex. « Nothing A059P »). */
        fun phoneName(): String {
            val brand = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            return if (Build.MODEL.startsWith(brand, ignoreCase = true)) Build.MODEL else "$brand ${Build.MODEL}"
        }
    }
}
