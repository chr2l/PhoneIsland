package com.maitre.island.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.IslandStyle
import com.maitre.island.Prefs
import com.maitre.island.media.MediaState
import com.maitre.island.messages.IncomingMessage
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val LookMuted = Color(0xFF9A9A9A)

/** Onglet Île : apparence de l'île, avec un aperçu animé en direct. */
@Composable
fun AppearanceSection() {
    val ctx = LocalContext.current
    val style by Prefs.style.collectAsState()
    fun update(s: IslandStyle) = Prefs.setStyle(ctx, s)

    Section("Aperçu") {
        Text(
            "L'aperçu s'ouvre et se referme tout seul (musique, puis message). L'île en haut de l'écran change en même temps.",
            color = LookMuted, fontSize = 14.sp,
        )
        IslandPreview(style)
        if (style != IslandStyle()) {
            TextButton(onClick = { Prefs.resetStyle(ctx) }) { Text("Revenir à l'apparence par défaut") }
        }
    }

    Section("Taille") {
        Text("Île fermée", color = LookMuted, fontSize = 13.sp)
        StyleSlider("Largeur au repos", style.idleWidthDp, 50..140, "dp") { update(style.copy(idleWidthDp = it)) }
        StyleSlider("Largeur avec musique ou activité", style.wideWidthDp, 100..220, "dp") { update(style.copy(wideWidthDp = it)) }
        StyleSlider("Hauteur", style.pillHeightDp, 22..44, "dp") { update(style.copy(pillHeightDp = it)) }
        Text("Île ouverte", color = LookMuted, fontSize = 13.sp)
        StyleSlider("Largeur", style.openWidthDp, 260..360, "dp") { update(style.copy(openWidthDp = it)) }
        Label("Hauteur")
        ChoiceRow(ISLAND_OPEN_SPACING, style.openSpacing) { update(style.copy(openSpacing = it)) }
        Text("Le curseur « Taille de l'île » plus haut agrandit ou réduit tout en même temps.", color = LookMuted, fontSize = 12.sp)
    }

    Section("Couleurs et forme") {
        Label("Couleur de l'île")
        Swatches(ISLAND_BACKGROUNDS, style.background) { update(style.copy(background = it)) }

        Label("Couleur d'accent")
        Swatches(ISLAND_ACCENTS, style.accent) { update(style.copy(accent = it)) }
        Text("Utilisée pour le contour, le halo, l'égaliseur et les réponses rapides.", color = LookMuted, fontSize = 12.sp)

        Label("Contour")
        ChoiceRow(ISLAND_BORDERS, style.border) { update(style.copy(border = it)) }

        ToggleRow("Halo lumineux autour de l'île", null, style.glow, enabled = true) { update(style.copy(glow = it)) }

        Label("Animation")
        ChoiceRow(ISLAND_ANIMATIONS, style.animation) { update(style.copy(animation = it)) }

        StyleSlider("Arrondi des coins", style.roundPct, 20..100, "%") { update(style.copy(roundPct = it)) }
        StyleSlider("Opacité", style.opacityPct, 40..100, "%") { update(style.copy(opacityPct = it)) }
    }

    Section("Fond selon l'activité") {
        Text(
            "« Couleur de l'image » reprend la couleur principale de la pochette d'album ou de la photo du contact.",
            color = LookMuted, fontSize = 13.sp,
        )
        Label("Musique")
        ChoiceRow(ISLAND_BG_MODES, style.bgMusic) { update(style.copy(bgMusic = it)) }
        Label("Messages")
        ChoiceRow(ISLAND_BG_MODES, style.bgMessage) { update(style.copy(bgMessage = it)) }
        Label("Appels")
        ChoiceRow(ISLAND_BG_MODES, style.bgCall) { update(style.copy(bgCall = it)) }
        Label("Autres activités (Maps, Uber, minuteur…)")
        ChoiceRow(ISLAND_BG_MODES, style.bgLive) { update(style.copy(bgLive = it)) }
    }

    Section("Boutons et barre de progression") {
        Text("Pour la musique, les appels et les activités en direct.", color = LookMuted, fontSize = 13.sp)
        Label("Gros boutons (lecture, décrocher…)")
        ChoiceRow(ISLAND_BUTTON_SHAPES, style.buttonShape) { update(style.copy(buttonShape = it)) }
        Label("Barre de progression")
        ChoiceRow(ISLAND_PROGRESS_STYLES, style.progressStyle) { update(style.copy(progressStyle = it)) }
        Text("Dans la musique, touche ou fais glisser la barre pour avancer dans le morceau.", color = LookMuted, fontSize = 12.sp)
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = Color.White, fontSize = 14.sp)
}

/** Pastilles de couleur, celle choisie est entourée. */
@Composable
private fun Swatches(colors: List<Pair<String, Color>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        colors.forEachIndexed { i, (name, color) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(if (i == selected) 3.dp else 1.dp, if (i == selected) Color.White else Color(0xFF444444), CircleShape)
                        .clickable { onSelect(i) },
                )
                Text(name, color = if (i == selected) Color.White else LookMuted, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun StyleSlider(label: String, value: Int, range: IntRange, unit: String, onChange: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("$value $unit", color = LookMuted, fontSize = 13.sp)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

/** La vraie île, dessinée avec de fausses données, qui s'ouvre et se referme en boucle. */
@Composable
private fun IslandPreview(style: IslandStyle) {
    val adjust by Prefs.adjust.collectAsState()
    var mode by remember { mutableStateOf(IslandMode.Collapsed) }
    LaunchedEffect(Unit) {
        val steps = listOf(IslandMode.Media, IslandMode.Collapsed, IslandMode.Message, IslandMode.Collapsed)
        var i = 0
        while (true) {
            delay(2400)
            mode = steps[i % steps.size]
            i++
        }
    }
    val media = remember {
        MediaState("", "Titre du morceau", "Artiste", fakeImage(0xFFE0603A.toInt(), 0xFF7A2E8C.toInt()), true,
            SystemClock.elapsedRealtime(), SystemClock.elapsedRealtime(), 1f, 200_000L)
    }
    val message = remember {
        IncomingMessage(
            id = 0, key = "preview", packageName = "", appName = "Messages", sender = "Léa",
            text = "On se retrouve à 20 h ?", avatar = fakeImage(0xFF3A7BE0.toInt(), 0xFF2EC4A0.toInt()), appIcon = null, open = null,
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(270.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF5B6B8C), Color(0xFF2C3346)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Island(
            mode = mode,
            media = media,
            message = message,
            scale = adjust.scale,
            onOpenMessage = {},
            onModeChange = {},
            onOpenApp = {},
            onDrag = { _, _ -> },
            onDragEnd = {},
            cameraClearDp = 8f,
            style = style,
        )
        // Aperçu seulement : on bloque les touches pour ne rien déclencher.
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
    }
}

/** Image de démonstration en dégradé (pochette ou photo), pour tester « Couleur de l'image ». */
private fun fakeImage(from: Int, to: Int): Bitmap {
    val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    val paint = Paint().apply { shader = LinearGradient(0f, 0f, 96f, 96f, from, to, Shader.TileMode.CLAMP) }
    Canvas(bmp).drawRect(0f, 0f, 96f, 96f, paint)
    return bmp
}
