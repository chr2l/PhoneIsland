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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.maitre.island.DEFAULT_PILL_HEIGHT_DP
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

/** Couleur d'accent et épaisseur de pilule, transmises aux éléments de l'île. */
val LocalIslandAccent = compositionLocalOf { Accent }
val LocalPillHeight = compositionLocalOf { DEFAULT_PILL_HEIGHT_DP.toFloat() }

/** Traduit les réglages d'apparence en couleurs et animations Compose. */
class IslandLook(private val style: IslandStyle) {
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
