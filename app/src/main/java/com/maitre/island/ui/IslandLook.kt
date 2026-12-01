package com.maitre.island.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.palette.graphics.Palette
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.maitre.island.IslandStyle

/** Couleurs proposées pour le fond de l'île. */
val ISLAND_BACKGROUNDS = listOf(
    "Noir" to Color(0xFF000000),
    "Graphite" to Color(0xFF1E1E22),
    "Nuit" to Color(0xFF0E1A33),
    "Prune" to Color(0xFF2A1030),
    "Forêt" to Color(0xFF0F2A1C),
    "Bordeaux" to Color(0xFF33100F),
)

/** Couleurs proposées pour l'accent (contour, halo, égaliseur, réponses rapides). */
val ISLAND_ACCENTS = listOf(
    "Corail" to Accent,
    "Bleu" to Color(0xFF4DA3FF),
    "Vert" to Color(0xFF34C759),
    "Violet" to Color(0xFFAF7BFF),
    "Rose" to Color(0xFFFF6FB1),
    "Jaune" to Color(0xFFFFD60A),
    "Blanc" to Color(0xFFFFFFFF),
)

val ISLAND_BORDERS = listOf("Aucun", "Fin", "Épais")
val ISLAND_ANIMATIONS = listOf("Douce", "Rebond", "Rapide", "Sans")
val ISLAND_OPEN_SPACING = listOf("Compacte", "Normale", "Aérée")
val ISLAND_BG_MODES = listOf("Couleur de l'île", "Couleur de l'image", "Aucun fond")
val ISLAND_BUTTON_SHAPES = listOf("Ronds", "Carrés", "Sans fond")
val ISLAND_PROGRESS_STYLES = listOf("Curseur", "Fine", "Épaisse")

/** Couleur d'accent et réglages d'apparence, transmis aux éléments de l'île. */
val LocalIslandAccent = compositionLocalOf { Accent }
val LocalIslandStyle = compositionLocalOf { IslandStyle() }

/** Marge verticale des panneaux ouverts selon « Hauteur ouverte ». */
@Composable
fun panelPadV(): Dp = when (LocalIslandStyle.current.openSpacing) {
    0 -> 7.dp
    2 -> 18.dp
    else -> 12.dp
}

@Composable
fun panelWidth(): Dp = LocalIslandStyle.current.openWidthDp.coerceIn(260, 360).dp

/** Forme des gros boutons (lecture, décrocher…), ou null pour « sans fond ». */
@Composable
fun bigButtonShape(): Shape? = when (LocalIslandStyle.current.buttonShape) {
    1 -> RoundedCornerShape(30)
    2 -> null
    else -> CircleShape
}

/** Gros bouton rond / carré / sans fond selon les réglages. */
@Composable
fun BigButton(icon: ImageVector, label: String, container: Color, content: Color, size: Dp = 56.dp, onClick: () -> Unit) {
    val shape = bigButtonShape()
    Box(
        Modifier
            .size(size)
            .clip(shape ?: CircleShape)
            .then(if (shape != null) Modifier.background(container) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (shape != null) content else container, modifier = Modifier.size(size * if (shape != null) 0.55f else 0.75f))
    }
}

/** Épaisseur d'une barre de progression selon les réglages. */
@Composable
fun progressThickness(): Dp = when (LocalIslandStyle.current.progressStyle) {
    1 -> 3.dp
    2 -> 9.dp
    else -> 4.dp
}

/**
 * Barre de progression qu'on peut toucher ou faire glisser pour avancer dans le morceau.
 * Style « Curseur » : le curseur Material ; « Fine » / « Épaisse » : une simple barre.
 */
@Composable
fun SeekBar(fraction: Float, color: Color, onDrag: (Float) -> Unit, onDone: () -> Unit) {
    if (LocalIslandStyle.current.progressStyle == 0) {
        Slider(
            value = fraction,
            onValueChange = onDrag,
            onValueChangeFinished = onDone,
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = Color(0x33FFFFFF)),
        )
        return
    }
    val drag by rememberUpdatedState(onDrag)
    val done by rememberUpdatedState(onDone)
    val h = progressThickness()
    var width by remember { mutableFloatStateOf(1f) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { drag((it.x / width).coerceIn(0f, 1f)); done() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { done() },
                    onDragCancel = { done() },
                ) { change, _ -> drag((change.position.x / width).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF)))
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(h).clip(RoundedCornerShape(50)).background(color))
    }
}

/** Couleur dominante d'une image, assombrie pour que le texte blanc reste lisible. */
fun dominantColor(bitmap: Bitmap?): Color? {
    if (bitmap == null) return null
    val rgb = runCatching {
        val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
        val p = Palette.from(soft).maximumColorCount(12).generate()
        (p.vibrantSwatch ?: p.dominantSwatch)?.rgb
    }.getOrNull() ?: return null
    return lerp(Color(rgb), Color.Black, 0.45f)
}

/** Traduit les réglages d'apparence en couleurs et animations Compose. */
class IslandLook(private val style: IslandStyle) {
    /** Fond selon ce qui est affiché (0 couleur de l'île, 1 couleur de l'image, 2 aucun fond). */
    fun backgroundFor(mode: Int, imageColor: Color?): Color = when (mode) {
        1 -> imageColor?.copy(alpha = background.alpha) ?: background
        2 -> Color.Transparent
        else -> background
    }

    val background: Color = ISLAND_BACKGROUNDS.getOrElse(style.background) { ISLAND_BACKGROUNDS[0] }.second
        .copy(alpha = style.opacityPct.coerceIn(40, 100) / 100f)
    val accent: Color = ISLAND_ACCENTS.getOrElse(style.accent) { ISLAND_ACCENTS[0] }.second
    val borderWidth: Dp = when (style.border) {
        1 -> 1.dp
        2 -> 2.5.dp
        else -> 0.dp
    }

    val cornerSpec: AnimationSpec<Dp> = when (style.animation) {
        1 -> spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
        2 -> spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)
        3 -> snap()
        else -> spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
    }

    private fun sizeSpec(): FiniteAnimationSpec<IntSize> = when (style.animation) {
        1 -> spring(dampingRatio = 0.6f, stiffness = 320f)
        2 -> spring(dampingRatio = 0.9f, stiffness = 900f)
        3 -> snap()
        else -> spring(dampingRatio = 0.82f, stiffness = 380f)
    }

    /** Passage d'un contenu à l'autre (pilule ↔ panneau) selon le style choisi. */
    fun <S> AnimatedContentTransitionScope<S>.transition(): ContentTransform {
        val (enter, exit) = when (style.animation) {
            2 -> (fadeIn(tween(120, delayMillis = 40)) + scaleIn(tween(150, delayMillis = 30), initialScale = 0.94f)) to
                (fadeOut(tween(60)) + scaleOut(tween(80), targetScale = 0.97f))
            3 -> EnterTransition.None to ExitTransition.None
            1 -> (fadeIn(tween(220, delayMillis = 90)) + scaleIn(spring(dampingRatio = 0.5f, stiffness = 400f), initialScale = 0.85f)) to
                (fadeOut(tween(90)) + scaleOut(tween(120), targetScale = 0.96f))
            else -> (fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(260, delayMillis = 60), initialScale = 0.92f)) to
                (fadeOut(tween(90)) + scaleOut(tween(120), targetScale = 0.96f))
        }
        val size = sizeSpec()
        return (enter togetherWith exit).using(SizeTransform(clip = true) { _, _ -> size })
    }
}
