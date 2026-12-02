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
import com.maitre.island.live.LiveReader
import com.maitre.island.messages.MessageSources
import androidx.compose.foundation.layout.widthIn
import com.maitre.island.media.MediaState
import com.maitre.island.messages.IncomingMessage
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Petit indicateur à droite de l'île ouverte, au niveau de l'icône
 * (nom de l'appli, son icône, ou une petite animation). Un choix par activité.
 */
const val SIDE_NONE = 0
const val SIDE_NAME = 1
const val SIDE_ICON = 2
const val SIDE_ICON_NAME = 3
const val SIDE_ANIM = 4

val CAMERA_SIDE_CHOICES = listOf("Rien", "Nom", "Icône", "Icône + nom", "Animation")

/**
 * Choix enregistré pour chaque appli / activité. Clés : "music", "msg_<source>", "live_<activité>".
 * Partagé entre l'overlay et l'écran de l'appli (même processus) : [version] change à chaque réglage.
 */
object CameraSidePrefs {
    val version = MutableStateFlow(0)
    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    fun default(key: String): Int = when {
        key == "music" -> SIDE_ANIM
        key == "live_calls" -> SIDE_ANIM
        key.startsWith("msg_") -> SIDE_NONE // le nom de l'appli est déjà à côté de l'expéditeur
        else -> SIDE_ICON
    }

    fun get(c: Context, key: String): Int = sp(c).getInt("side2_$key", default(key))

    fun set(c: Context, key: String, value: Int) {
        sp(c).edit().putInt("side2_$key", value).apply()
        version.value++
    }

    fun keyFor(live: LiveActivity) = LiveReader.featureOf(live).key
    fun keyFor(message: IncomingMessage) = "msg_" + (MessageSources.forPackage(message.packageName)?.id ?: "others")
}

/**
 * Petit indicateur à droite, au niveau de l'icône / du titre de l'île ouverte
 * (nom de l'appli, son icône, ou une petite animation). Rien si l'appli est réglée sur « Rien ».
 */
@Composable
internal fun SideIndicator(
    key: String,
    packageName: String,
    fallbackName: String,
    color: Color,
    icon: Bitmap? = null,
    music: Boolean = false,
    playing: Boolean = false,
) {
    val ctx = LocalContext.current
    val version by CameraSidePrefs.version.collectAsState()
    val choice = remember(version, key) { CameraSidePrefs.get(ctx, key) }
    if (choice == SIDE_NONE) return
    Spacer(Modifier.width(8.dp))
    Box(Modifier.padding(end = 4.dp)) {
        SideContent(SideInfo(choice, packageName, fallbackName, icon, color, music, playing))
    }
}

/** Ce qu'il y a à montrer. */
private class SideInfo(
    val choice: Int,
    val packageName: String,
    val fallbackName: String,
    val icon: Bitmap?,
    val color: Color,
    val music: Boolean = false,
    val playing: Boolean = false,
)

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
            Image(img, null, Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
        }
        if (showName) {
            Text(
                label, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 80.dp),
            )
        }
    }
}

/** Petites barres de son, plus fines que celles de la pilule. */
@Composable
private fun MiniBars(playing: Boolean, color: Color) {
    val t = rememberInfiniteTransition(label = "sideBars")
    Row(Modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        listOf(380, 520, 300, 460, 340).forEachIndexed { i, ms ->
            val f by t.animateFloat(0.2f, 1f, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "b$i")
            Box(
                Modifier
                    .width(3.dp)
                    .height((16 * (if (playing) f else 0.2f)).dp)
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

internal fun LiveKind.sideLabel(): String = when (this) {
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

/** Réglage dans la page d'une appli / activité. */
@Composable
fun SideIndicatorSection(key: String) {
    val ctx = LocalContext.current
    val version by CameraSidePrefs.version.collectAsState()
    val value = remember(version, key) { CameraSidePrefs.get(ctx, key) }
    Section("Petit indicateur à droite") {
        Text(
            "Quand l'île est ouverte, à droite au niveau de l'icône : nom de l'appli, son icône, une petite animation, ou rien.",
            color = Color(0xFF9A9A9A), fontSize = 14.sp,
        )
        ChoiceRow(CAMERA_SIDE_CHOICES, value) { CameraSidePrefs.set(ctx, key, it) }
    }
}
