package com.maitre.island.ui

import android.graphics.Bitmap
import android.media.AudioManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Euro
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.live.CallAudio
import com.maitre.island.live.AlertKind
import com.maitre.island.live.IslandAlert
import com.maitre.island.live.LiveActivity
import com.maitre.island.live.LiveKind
import com.maitre.island.live.LiveTap
import com.maitre.island.live.WorkoutInfo
import com.maitre.island.live.WorkoutPrefs
import kotlinx.coroutines.delay

private val LiveMuted = Color(0xFF9A9A9A)
private val LiveRaised = Color(0xFF242424)
private val Green = Color(0xFF34C759)
private val Red = Color(0xFFFF453A)
private val Blue = Color(0xFF4DA3FF)
private val Orange = Color(0xFFFF9F0A)

/** Alertes courtes (un titre et un mot) : panneau plus étroit. */
private val SMALL_ALERTS = setOf(AlertKind.Ringer, AlertKind.Wifi, AlertKind.Vpn, AlertKind.Hotspot, AlertKind.Flashlight)

private fun LiveKind.icon(): ImageVector = when (this) {
    LiveKind.Call -> Icons.Rounded.Call
    LiveKind.Alarm -> Icons.Rounded.Alarm
    LiveKind.Navigation -> Icons.Rounded.Navigation
    LiveKind.Timer, LiveKind.Stopwatch -> Icons.Rounded.Timer
    LiveKind.Ride -> Icons.Rounded.LocalTaxi
    LiveKind.Download -> Icons.Rounded.Download
    LiveKind.Workout -> Icons.Rounded.FitnessCenter
    LiveKind.Assistant -> Icons.Rounded.AutoAwesome
    LiveKind.Grocery -> Icons.Rounded.ShoppingCart
    LiveKind.Payment -> Icons.Rounded.Euro
    LiveKind.Backup -> Icons.Rounded.CloudUpload
}

private fun LiveKind.color(): Color = when (this) {
    LiveKind.Call -> Green
    LiveKind.Alarm, LiveKind.Timer, LiveKind.Stopwatch -> Orange
    LiveKind.Navigation, LiveKind.Download -> Blue
    LiveKind.Ride -> Color.White
    LiveKind.Workout -> Green
    LiveKind.Assistant -> Accent
    LiveKind.Grocery -> Orange
    LiveKind.Payment -> Green
    LiveKind.Backup -> Blue
}

/** Pas de valeur à afficher mais quelque chose avance (téléchargement qui démarre, IA qui répond). */
private fun LiveActivity.spinning(value: String) =
    ((kind == LiveKind.Download || kind == LiveKind.Backup) && (progress == null || progress < 0f || value.isEmpty())) ||
        (kind == LiveKind.Assistant && until == null && value.isEmpty())

/** Heure actuelle, rafraîchie une fois par seconde, pile au changement de seconde (pour les chronos). */
@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000 + 5)
        }
    }
    return now
}

private fun formatClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** Durée d'un appel, temps restant d'un minuteur… ou le texte court de la notification. */
@Composable
private fun liveValue(live: LiveActivity): String {
    val base = live.chronoBase
    if (base != null) {
        val now = rememberNow()
        return formatClock(if (live.countDown) base - now else now - base)
    }
    if ((live.kind == LiveKind.Download || live.kind == LiveKind.Backup) && live.progress != null && live.progress >= 0f) {
        return "${(live.progress * 100).toInt()} %"
    }
    return live.short
}

// ---------- Pilule repliée ----------

/** Contenu de la pilule repliée : une icône à gauche de la caméra, la valeur à droite. */
@Composable
fun LivePillContent(live: LiveActivity, scale: Float) {
    if (live.kind == LiveKind.Workout && live.workout != null) {
        WorkoutPill(live, live.workout, scale)
        return
    }
    val color = live.kind.color()
    // Ne bat que pendant une sonnerie : sinon l'icône reste immobile et l'écran n'est pas redessiné pour rien.
    val t = rememberSlowClock(live.ringing)
    val s = if (live.ringing && t > 0) 1f + 0.25f * wave(t, 1000) else 1f
    val iconSize = (20 * scale).dp
    if (live.kind == LiveKind.Navigation && live.image != null) {
        LiveImage(live.image, iconSize, RoundedCornerShape(4.dp))
    } else {
        Icon(live.kind.icon(), null, tint = color, modifier = Modifier.size(iconSize).scale(s))
    }
    val value = liveValue(live)
    if (live.spinning(value)) {
        SlowSpinner(iconSize, color)
    } else {
        Text(
            value.ifEmpty { if (live.ringing) "…" else "" },
            color = color, fontSize = (13 * scale).sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

/** Contenu de la petite bulle séparée (deuxième activité) : photo, flèche Maps ou icône colorée. */
@Composable
fun LiveBubbleContent(live: LiveActivity, size: Dp) {
    if (live.image != null) {
        LiveImage(live.image, size, if (live.kind == LiveKind.Navigation) RoundedCornerShape(4.dp) else CircleShape)
    } else {
        Icon(live.kind.icon(), null, tint = live.kind.color(), modifier = Modifier.size(size))
    }
}

// ---------- Panneau ouvert ----------

@Composable
fun LivePanel(live: LiveActivity, onTap: (LiveTap) -> Unit, onClose: () -> Unit) {
    Column(Modifier.width(panelWidth()).padding(horizontal = 14.dp, vertical = panelPadV())) {
        Row(
            Modifier.fillMaxWidth().clickable { onTap(LiveTap.Open) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (live.image != null) {
                LiveImage(live.image, 44.dp, if (live.kind == LiveKind.Call) CircleShape else RoundedCornerShape(10.dp))
            } else {
                Box(Modifier.size(44.dp).clip(CircleShape).background(LiveRaised), contentAlignment = Alignment.Center) {
                    Icon(live.kind.icon(), null, tint = live.kind.color(), modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    live.title.ifEmpty { live.text }, color = Color.White, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (live.title.isNotEmpty() && live.text.isNotEmpty()) {
                    Text(live.text, color = LiveMuted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (live.stale) {
                    val min = ((System.currentTimeMillis() - live.updatedAt) / 60_000L).coerceAtLeast(1)
                    Text("Pas de nouvelles depuis $min min", color = Orange, fontSize = 12.sp, maxLines = 1)
                }
            }
            val (value, valueColor) = if (live.workout != null) workoutRight(live, live.workout, avoidDuration = false)
                else liveValue(live) to live.kind.color()
            if (value.isNotEmpty() && live.kind != LiveKind.Navigation) {
                Spacer(Modifier.width(8.dp))
                Text(value, color = valueColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            SideIndicator(CameraSidePrefs.keyFor(live), live.packageName, live.kind.sideLabel(), live.kind.color())
            if (!live.ringing) {
                IconButton(
                    onClick = { if (live.until != null) onTap(LiveTap.Dismiss) else onClose() },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Rounded.Close, "Fermer", tint = LiveMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (live.progress != null) {
            Spacer(Modifier.height(10.dp))
            if (live.progress >= 0f) {
                LinearProgressIndicator(
                    progress = { live.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(progressThickness()).clip(RoundedCornerShape(50)),
                    color = live.kind.color(), trackColor = LiveRaised,
                    gapSize = 0.dp, drawStopIndicator = {},
                )
            } else {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().height(progressThickness()).clip(RoundedCornerShape(50)),
                    color = live.kind.color(), trackColor = LiveRaised,
                )
            }
        }

        if (live.kind == LiveKind.Call) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (!live.ringing) {
                    val muted by CallAudio.muted.collectAsState()
                    val speaker by CallAudio.speaker.collectAsState()
                    RoundButton(
                        if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, "Muet",
                        if (muted) Color.White else LiveRaised, if (muted) Color.Black else Color.White,
                    ) { onTap(LiveTap.Mute) }
                    RoundButton(
                        Icons.AutoMirrored.Rounded.VolumeUp, "Haut-parleur",
                        if (speaker) Color.White else LiveRaised, if (speaker) Color.Black else Color.White,
                    ) { onTap(LiveTap.Speaker) }
                }
                RoundButton(Icons.Rounded.CallEnd, if (live.ringing) "Refuser" else "Raccrocher", Red) { onTap(LiveTap.Decline) }
                if (live.ringing) RoundButton(Icons.Rounded.Call, "Décrocher", Green) { onTap(LiveTap.Answer) }
            }
        } else if (live.workout != null) {
            WorkoutControls(live, live.workout, onTap)
        } else if (live.actions.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                live.actions.forEach { a -> ActionPill(a.label) { onTap(LiveTap.Action(a)) } }
            }
        }
    }
}

// ---------- Séance de sport (Hevy, Strong, JEFIT…) ----------

/** Pilule repliée d'une séance : à gauche le choix de l'utilisateur, à droite le repos puis reps × poids. */
@Composable
private fun WorkoutPill(live: LiveActivity, w: WorkoutInfo, scale: Float) {
    val ctx = LocalContext.current
    val left = remember(live) { WorkoutPrefs.left(ctx) }
    val iconSize = (20 * scale).dp
    val font = (13 * scale).sp
    val leftText = when (left) {
        WorkoutPrefs.LEFT_SET -> w.setShort
        WorkoutPrefs.LEFT_SESSION -> if (w.exerciseNo != null) w.sessionShort else ""
        WorkoutPrefs.LEFT_DURATION -> w.workoutStart?.let { formatClock(rememberNow() - it) }.orEmpty()
        else -> ""
    }
    when {
        leftText.isNotEmpty() -> Text(leftText, color = Green, fontSize = font, fontWeight = FontWeight.SemiBold, maxLines = 1)
        left == WorkoutPrefs.LEFT_SESSION && w.progress != null -> CircularProgressIndicator(
            progress = { w.progress.coerceIn(0f, 1f) }, modifier = Modifier.size(iconSize * 0.9f),
            color = Green, trackColor = LiveRaised, strokeWidth = (2.5f * scale).dp, gapSize = 0.dp,
        )
        else -> Icon(Icons.Rounded.FitnessCenter, null, tint = Green, modifier = Modifier.size(iconSize))
    }
    val (value, color) = workoutRight(live, w, avoidDuration = left == WorkoutPrefs.LEFT_DURATION)
    Text(
        value, color = color, fontSize = if (value.length > 6) font * 0.85f else font,
        fontWeight = FontWeight.SemiBold, maxLines = 1,
    )
}

/**
 * Valeur de droite d'une séance : temps de repos restant (orange) ; repos fini → reps × poids
 * de la série suivante (si activé) ; sinon durée de la séance.
 */
@Composable
private fun workoutRight(live: LiveActivity, w: WorkoutInfo, avoidDuration: Boolean): Pair<String, Color> {
    val ctx = LocalContext.current
    val next = remember(live) { WorkoutPrefs.nextAfterRest(ctx) }
    val now = if (w.restEnd != null || w.workoutStart != null) rememberNow() else System.currentTimeMillis()
    return when {
        w.restEnd != null && w.restEnd > now -> formatClock(w.restEnd - now + 999) to Orange
        next && w.repsWeight.isNotEmpty() -> w.repsWeight to Color.White
        w.workoutStart != null && !avoidDuration -> formatClock(now - w.workoutStart) to Green
        w.restEnd == null && live.chronoBase == null -> live.short to Green
        else -> "" to Green
    }
}

/** Panneau ouvert d'une séance : réglage du repos, puis le gros bouton « Valider la série ». */
@Composable
private fun WorkoutControls(live: LiveActivity, w: WorkoutInfo, onTap: (LiveTap) -> Unit) {
    val now = if (w.restEnd != null) rememberNow() else 0L
    val resting = w.restEnd != null && w.restEnd > now
    val used = setOfNotNull(w.complete?.label, w.skip?.label, w.minus?.label, w.plus?.label)
    val restButtons = if (resting) listOfNotNull(w.minus, w.skip, w.plus) else emptyList()
    val others = live.actions.filter { it.label !in used }
    if (restButtons.isNotEmpty() || others.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            (restButtons + others).take(4).forEach { a -> ActionPill(a.label) { onTap(LiveTap.Action(a)) } }
        }
    }
    Spacer(Modifier.height(12.dp))
    val label = when {
        w.complete != null -> "Valider la série" + (w.repsWeight.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "")
        else -> "Ouvrir pour valider la série"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(if (resting) LiveRaised else Green)
            .clickable { w.complete?.let { onTap(LiveTap.Action(it)) } ?: onTap(LiveTap.Open) }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Check, null, tint = if (resting) Color.White else Color.Black, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (resting) Color.White else Color.Black, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActionPill(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 13.sp, maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(LiveRaised)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, color: Color, content: Color = Color.White, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BigButton(icon, label, container = color, content = content, onClick = onClick)
        Spacer(Modifier.height(4.dp))
        Text(label, color = LiveMuted, fontSize = 12.sp)
    }
}

@Composable
private fun LiveImage(bitmap: Bitmap, size: Dp, shape: RoundedCornerShape) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Image(image, null, Modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
}

// ---------- Alertes passagères : charge, écouteurs, mode sonnerie ----------

@Composable
fun AlertPanel(alert: IslandAlert, onClose: () -> Unit) {
    Row(
        Modifier
            .width(if (alert.kind in SMALL_ALERTS) 240.dp else panelWidth().coerceAtMost(320.dp))
            .clickable(onClick = onClose)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (alert.kind) {
            AlertKind.Charging -> ChargingBattery(alert.level ?: 0)
            AlertKind.Bluetooth -> Box(
                Modifier.size(40.dp).clip(CircleShape).background(LiveRaised),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Headphones, null, tint = Blue, modifier = Modifier.size(24.dp)) }
            AlertKind.Ringer -> RingerIcon(alert.ringerMode)
            AlertKind.BatteryLow -> AlertIcon(Icons.Rounded.BatteryAlert, Red)
            AlertKind.Wifi -> AlertIcon(if (alert.on) Icons.Rounded.Wifi else Icons.Rounded.WifiOff, if (alert.on) Blue else LiveMuted)
            AlertKind.Vpn -> AlertIcon(Icons.Rounded.VpnKey, if (alert.on) Green else LiveMuted)
            AlertKind.Hotspot -> AlertIcon(Icons.Rounded.WifiTethering, if (alert.on) Orange else LiveMuted)
            AlertKind.Flashlight -> AlertIcon(if (alert.on) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, if (alert.on) Color(0xFFFFD60A) else LiveMuted)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(alert.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (alert.text.isNotEmpty()) Text(alert.text, color = LiveMuted, fontSize = 13.sp, maxLines = 1)
        }
        if (alert.level != null && alert.kind != AlertKind.Ringer) {
            Text(
                "${alert.level} %",
                color = when (alert.kind) {
                    AlertKind.Charging -> Green
                    AlertKind.BatteryLow -> Red
                    else -> Color.White
                },
                fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Icône ronde d'une petite alerte (Wi-Fi, VPN, lampe…), qui apparaît avec un léger rebond. */
@Composable
private fun AlertIcon(icon: ImageVector, tint: Color) {
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(icon) { pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f)) }
    Box(
        Modifier.size(40.dp).scale(pop.value).clip(CircleShape).background(LiveRaised),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp)) }
}

/** Batterie qui se remplit jusqu'au niveau actuel, avec un éclair. */
@Composable
private fun ChargingBattery(level: Int) {
    val fill = remember { Animatable(0f) }
    LaunchedEffect(level) { fill.animateTo(level / 100f, tween(900)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(40.dp).height(20.dp)
                .border(2.dp, Color(0xFF666666), RoundedCornerShape(5.dp))
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fill.value.coerceIn(0.04f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (level <= 20) Red else Green)
            )
            Icon(
                Icons.Rounded.Bolt, null, tint = Color.White,
                modifier = Modifier.size(14.dp).align(Alignment.Center),
            )
        }
        Box(Modifier.padding(start = 1.dp).width(3.dp).height(8.dp).clip(RoundedCornerShape(1.dp)).background(Color(0xFF666666)))
    }
}

/** Cloche qui tremble (sonnerie / vibreur) ou barrée (silencieux). */
@Composable
private fun RingerIcon(mode: Int) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(mode) {
        repeat(3) {
            shake.animateTo(18f, tween(70))
            shake.animateTo(-18f, tween(140))
        }
        shake.animateTo(0f, tween(70))
    }
    val (icon, color) = when (mode) {
        AudioManager.RINGER_MODE_SILENT -> Icons.Rounded.NotificationsOff to Red
        AudioManager.RINGER_MODE_VIBRATE -> Icons.Rounded.Vibration to Orange
        else -> Icons.Rounded.NotificationsActive to Color.White
    }
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(if (mode == AudioManager.RINGER_MODE_SILENT) Red.copy(alpha = 0.2f) else LiveRaised),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp).rotate(shake.value))
    }
}
