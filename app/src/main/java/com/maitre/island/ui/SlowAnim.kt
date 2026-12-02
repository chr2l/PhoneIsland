package com.maitre.island.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maitre.island.Prefs
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos

/**
 * Horloge lente pour les petites animations en boucle de l'île (barres de musique, point qui respire…).
 *
 * Les animations Compose normales redessinent à chaque image de l'écran : 120 fois par seconde
 * sur le Nothing Phone. Pour des barres de 3 pixels, 15 images par seconde suffisent largement
 * et coûtent 8 fois moins de batterie. Renvoie 0 (image figée) si [running] est faux
 * ou si le mode « Économie de batterie » est allumé.
 */
@Composable
fun rememberSlowClock(running: Boolean = true): Long {
    val eco by Prefs.eco.collectAsState()
    var t by remember { mutableLongStateOf(0L) }
    val on = running && !eco
    LaunchedEffect(on) {
        if (!on) {
            t = 0L
            return@LaunchedEffect
        }
        while (true) {
            // Suit l'horloge d'images de Compose : elle s'arrête quand l'écran est éteint.
            withFrameMillis { t = it }
            delay(SLOW_FRAME_MS)
        }
    }
    return t
}

/** Va-et-vient doux entre 0 et 1 en [periodMs] millisecondes (aller + retour). */
fun wave(t: Long, periodMs: Int, phase: Float = 0f): Float {
    val x = ((t % periodMs).toFloat() / periodMs + phase) * 2f * PI.toFloat()
    return (1f - cos(x)) / 2f
}

/** Petite roue qui tourne (téléchargement, IA qui réfléchit), à 15 images par seconde. */
@Composable
fun SlowSpinner(size: Dp, color: Color, strokeWidth: Dp = 2.dp, modifier: Modifier = Modifier) {
    val t = rememberSlowClock()
    val angle = (t % 1000L) * 360f / 1000f
    Canvas(modifier.size(size)) {
        val w = strokeWidth.toPx()
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(w / 2, w / 2),
            size = Size(this.size.width - w, this.size.height - w),
            style = Stroke(w, cap = StrokeCap.Round),
        )
    }
}

private const val SLOW_FRAME_MS = 66L
