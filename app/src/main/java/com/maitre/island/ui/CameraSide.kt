package com.maitre.island.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.maitre.island.live.LiveActivity
import com.maitre.island.live.LiveKind
import com.maitre.island.media.MediaState
import com.maitre.island.messages.IncomingMessage
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * « À côté de la caméra » : quand l'île est ouverte, une petite info à droite du trou de la caméra
 * (nom de l'appli, son icône, ou une petite animation). Un choix par activité.
 */
const val SIDE_NONE = 0
const val SIDE_NAME = 1
const val SIDE_ICON = 2
const val SIDE_ICON_NAME = 3
const val SIDE_ANIM = 4

val CAMERA_SIDE_CHOICES = listOf("Rien", "Nom", "Icône", "Icône + nom", "Animation")

data class CameraSide(
    val music: Int = SIDE_ANIM,
    val message: Int = SIDE_NAME,
    val call: Int = SIDE_ANIM,
    val live: Int = SIDE_ICON_NAME,
)

/** Réglage partagé entre l'overlay et l'écran de l'appli (même processus). */
object CameraSidePrefs {
    private val state = MutableStateFlow<CameraSide?>(null)
    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    fun flow(c: Context): MutableStateFlow<CameraSide?> {
        if (state.value == null) {
            val p = sp(c)
            val d = CameraSide()
            state.value = CameraSide(
                music = p.getInt("side_music", d.music),
                message = p.getInt("side_msg", d.message),
                call = p.getInt("side_call", d.call),
                live = p.getInt("side_live", d.live),
            )
        }
        return state
    }

    fun set(c: Context, s: CameraSide) {
        state.value = s
        sp(c).edit()
            .putInt("side_music", s.music)
            .putInt("side_msg", s.message)
            .putInt("side_call", s.call)
            .putInt("side_live", s.live)
            .apply()
    }
}

/** Ce qu'il y a à montrer à côté de la caméra pour l'écran ouvert. */
private class SideInfo(
    val choice: Int,
    val packageName: String,
    val fallbackName: String,
    val icon: Bitmap?,
    val color: Color,
    val music: Boolean = false,
    val playing: Boolean = false,
)

/**
 * Bande en haut de l'île ouverte, à la hauteur de la caméra. Le trou reste au milieu,
 * l'info se met juste à sa droite. Remplace l'espace vide laissé pour la caméra.
 */
@Composable
internal fun CameraSideRow(
    mode: IslandMode,
    heightDp: Float,
    media: MediaState?,
    message: IncomingMessage?,
    live: LiveActivity?,
) {
    val ctx = LocalContext.current
    val prefs by remember { CameraSidePrefs.flow(ctx) }.collectAsState()
    val p = prefs ?: CameraSide()
    val accent = LocalIslandAccent.current
    val info = when (mode) {
        IslandMode.Media -> media?.let { SideInfo(p.music, it.packageName, "Musique", null, accent, music = true, playing = it.isPlaying) }
        IslandMode.Message -> message?.let { SideInfo(p.message, it.packageName, it.appName, it.appIcon, accent) }
        IslandMode.Live -> live?.let {
            val call = it.kind == LiveKind.Call
            SideInfo(if (call) p.call else p.live, it.packageName, if (call) "Appel" else it.kind.label(), null, it.kind.tint())
        }
        else -> null
    }
    if (info == null || info.choice == SIDE_NONE) {
        if (heightDp > 0f) Spacer(Modifier.height(heightDp.dp))
        return
    }
    // Un peu de place au minimum pour que l'info soit lisible (aperçu, caméra très haute).
    val h = heightDp.coerceAtLeast(18f)
    Row(Modifier.width(panelWidth()).height(h.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        // Le trou de la caméra, au centre.
        Spacer(Modifier.width(40.dp))
        Box(Modifier.weight(1f).padding(start = 6.dp, end = 22.dp), contentAlignment = Alignment.CenterStart) {
            SideContent(info)
        }
    }
}

@Composable
private fun SideContent(info: SideInfo) {
    val ctx = LocalContext.current
    val label = remember(info.packageName) { appLabel(ctx, info.packageName) } ?: info.fallbackName
    val icon = remember(info.packageName, info.icon) { info.icon ?: appIcon(ctx, info.packageName) }
    val showIcon = (info.choice == SIDE_ICON || info.choice == SIDE_ICON_NAME) && icon != null
    val showName = info.choice == SIDE_NAME || info.choice == SIDE_ICON_NAME ||
        (info.choice == SIDE_ICON && icon == null)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (info.choice == SIDE_ANIM) {
            if (info.music) MiniBars(info.playing, info.color) else PulseDot(info.color)
            return@Row
        }
        if (showIcon && icon != null) {
            val img = remember(icon) { icon.asImageBitmap() }
            Image(img, null, Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop)
        }
        if (showName) {
            Text(
                label, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** La musique affiche déjà ses barres animées à droite de la caméra. */
@Composable
internal fun musicBarsBesideCamera(): Boolean {
    val ctx = LocalContext.current
    val prefs by remember { CameraSidePrefs.flow(ctx) }.collectAsState()
    return (prefs ?: CameraSide()).music == SIDE_ANIM
}

/** Petites barres de son, plus fines que celles de la pilule. */
@Composable
private fun MiniBars(playing: Boolean, color: Color) {
    val t = rememberInfiniteTransition(label = "sideBars")
    Row(Modifier.height(12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        listOf(380, 520, 300, 460, 340).forEachIndexed { i, ms ->
            val f by t.animateFloat(0.2f, 1f, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "b$i")
            Box(
                Modifier
                    .width(2.dp)
                    .height((12 * (if (playing) f else 0.2f)).dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(color)
            )
        }
    }
}

/** Point qui respire doucement (appel en cours, message, activité). */
@Composable
private fun PulseDot(color: Color) {
    val t = rememberInfiniteTransition(label = "sideDot")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.size(12.dp).scale(0.6f + a * 0.4f).alpha(1f - a * 0.7f).clip(CircleShape).background(color))
        Box(Modifier.size(7.dp).alpha(0.6f + a * 0.4f).clip(CircleShape).background(color))
    }
}

private fun appLabel(ctx: Context, pkg: String): String? {
    if (pkg.isEmpty()) return null
    return runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()?.takeIf { it.isNotBlank() && it != pkg }
}

private fun appIcon(ctx: Context, pkg: String): Bitmap? {
    if (pkg.isEmpty()) return null
    return runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(48, 48) }.getOrNull()
}

private fun LiveKind.label(): String = when (this) {
    LiveKind.Call -> "Appel"
    LiveKind.Alarm -> "Alarme"
    LiveKind.Navigation -> "Trajet"
    LiveKind.Timer -> "Minuteur"
    LiveKind.Stopwatch -> "Chrono"
    LiveKind.Ride -> "Course"
    LiveKind.Download -> "Téléchargement"
    LiveKind.Workout -> "Sport"
    LiveKind.Assistant -> "IA"
    LiveKind.Grocery -> "Commande"
    LiveKind.Payment -> "Paiement"
    LiveKind.Backup -> "Sauvegarde"
}

private fun LiveKind.tint(): Color = when (this) {
    LiveKind.Call, LiveKind.Workout, LiveKind.Payment -> Color(0xFF34C759)
    LiveKind.Alarm, LiveKind.Timer, LiveKind.Stopwatch, LiveKind.Grocery -> Color(0xFFFF9F0A)
    LiveKind.Navigation, LiveKind.Download, LiveKind.Backup -> Color(0xFF4DA3FF)
    LiveKind.Ride -> Color.White
    LiveKind.Assistant -> Accent
}

/** Réglages dans l'onglet « L'île ». */
@Composable
fun CameraSideSection() {
    val ctx = LocalContext.current
    val prefs by remember { CameraSidePrefs.flow(ctx) }.collectAsState()
    val p = prefs ?: CameraSide()
    fun update(s: CameraSide) = CameraSidePrefs.set(ctx, s)
    Section("À droite de la caméra") {
        Text(
            "Quand l'île est ouverte, une petite info s'affiche juste à droite de la caméra. Choisis quoi montrer pour chaque activité.",
            color = Color(0xFF9A9A9A), fontSize = 14.sp,
        )
        SideChoice("Musique", p.music) { update(p.copy(music = it)) }
        SideChoice("Messages", p.message) { update(p.copy(message = it)) }
        SideChoice("Appels", p.call) { update(p.copy(call = it)) }
        SideChoice("Autres activités (minuteur, trajet…)", p.live) { update(p.copy(live = it)) }
    }
}

@Composable
private fun SideChoice(title: String, value: Int, onChange: (Int) -> Unit) {
    Text(title, color = Color.White, fontSize = 14.sp)
    ChoiceRow(CAMERA_SIDE_CHOICES, value, onChange)
}
