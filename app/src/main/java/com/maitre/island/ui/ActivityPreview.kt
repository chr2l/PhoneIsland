package com.maitre.island.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.BgItem
import com.maitre.island.Prefs
import com.maitre.island.demo.IslandDemo
import com.maitre.island.live.LiveFeature
import com.maitre.island.media.MediaState
import kotlinx.coroutines.delay

private val PreviewMuted = Color(0xFF9A9A9A)

/** Clé du fond de l'activité de la page, et son ancien réglage par catégorie (valeur par défaut). */
private fun bgKey(target: OptionsTarget): Pair<String, (com.maitre.island.IslandStyle) -> Int> = when (target) {
    is OptionsTarget.Message -> BgItem.message(target.source.id) to { it.bgMessage }
    is OptionsTarget.Live -> BgItem.live(target.feature.key) to {
        when (target.feature) {
            LiveFeature.Calls -> it.bgCall
            LiveFeature.Charging, LiveFeature.Bluetooth, LiveFeature.Ringer,
            LiveFeature.BatteryLow, LiveFeature.Network, LiveFeature.Flashlight -> 0
            else -> it.bgLive
        }
    }
    OptionsTarget.Music -> BgItem.MUSIC to { it.bgMusic }
}

/**
 * Haut de chaque page d'activité : la vraie île avec un faux exemple de cette activité,
 * qui s'ouvre et se referme en boucle, puis le choix du fond juste en dessous.
 * [version] change quand une option de la page change, pour refaire l'exemple.
 */
@Composable
fun ActivityPreviewSection(target: OptionsTarget, version: Any? = null) {
    val ctx = LocalContext.current
    val style by Prefs.style.collectAsState()
    val (key, fallback) = bgKey(target)
    val bg = style.bgFor(key, fallback(style))

    Section("Aperçu et fond") {
        ActivityPreview(target, version)
        Text("Fond de l'île pour cette activité", color = Color.White, fontSize = 14.sp)
        ChoiceRow(ISLAND_BG_MODES, bg) { Prefs.setItemBg(ctx, key, it) }
        Text(
            when (target) {
                OptionsTarget.Music -> "« Couleur de l'image » reprend la couleur principale de la pochette d'album."
                is OptionsTarget.Message -> "« Couleur de l'image » reprend la couleur de la photo du contact, ou de l'icône de l'appli."
                is OptionsTarget.Live -> "« Couleur de l'image » reprend la couleur de la photo (contact, chauffeur…). Sans image, c'est la couleur de l'île."
            },
            color = PreviewMuted, fontSize = 12.sp,
        )
    }
}

@Composable
private fun ActivityPreview(target: OptionsTarget, version: Any?) {
    val ctx = LocalContext.current
    val style by Prefs.style.collectAsState()
    val adjust by Prefs.adjust.collectAsState()

    val media = remember {
        MediaState("", "Titre du morceau", "Artiste", fakeImage(0xFFE0603A.toInt(), 0xFF7A2E8C.toInt()), true,
            SystemClock.elapsedRealtime(), SystemClock.elapsedRealtime(), 1f, 200_000L)
    }
    val message = remember(target, version) {
        (target as? OptionsTarget.Message)?.let { IslandDemo.sampleMessage(ctx, it.source) }
    }
    val live = remember(target, version) {
        (target as? OptionsTarget.Live)?.let { IslandDemo.sampleLive(ctx, it.feature, 3_600_000L) }
    }
    val alert = remember(target, version) {
        (target as? OptionsTarget.Live)?.let { IslandDemo.sampleAlert(it.feature) }
    }
    val openMode = when {
        target is OptionsTarget.Music -> IslandMode.Media
        message != null -> IslandMode.Message
        alert != null -> IslandMode.Alert
        live != null -> IslandMode.Live
        else -> IslandMode.Collapsed
    }

    var open by remember(target) { mutableStateOf(true) }
    LaunchedEffect(target) {
        while (true) {
            delay(if (open) 3200 else 1800)
            open = !open
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(250.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF5B6B8C), Color(0xFF2C3346)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Island(
            mode = if (open) openMode else IslandMode.Collapsed,
            media = if (target is OptionsTarget.Music) media else null,
            message = message,
            scale = adjust.scale,
            onOpenMessage = {},
            onModeChange = {},
            onOpenApp = {},
            onDrag = { _, _ -> },
            onDragEnd = {},
            live = live,
            alert = alert,
            cameraClearDp = 8f,
            style = style,
            showDots = false,
        )
        // Aperçu seulement : on bloque les touches pour ne rien déclencher.
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
    }
}

