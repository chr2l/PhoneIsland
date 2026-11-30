package com.maitre.island.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.clauwn.ClauWnState
import com.maitre.island.clauwn.QUICK_PROMPTS
import com.maitre.island.media.MediaRepository
import com.maitre.island.media.MediaState
import com.maitre.island.messages.IncomingMessage
import kotlinx.coroutines.delay

enum class IslandMode { Collapsed, Media, ClauWn, Message }

val Accent = Color(0xFFD97757)
private val Muted = Color(0xFF9A9A9A)
private val Raised = Color(0xFF242424)

@Composable
fun IslandTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent), content = content)
}

@Composable
fun Island(
    mode: IslandMode,
    media: MediaState?,
    clauwn: ClauWnState,
    message: IncomingMessage?,
    onOpenMessage: (IncomingMessage) -> Unit,
    onModeChange: (IslandMode) -> Unit,
    onCapture: (region: Boolean, prompt: String) -> Unit,
    onResetClauWn: () -> Unit,
    onCopy: (String) -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val expanded = mode != IslandMode.Collapsed
    val corner by animateDpAsState(if (expanded) 32.dp else 20.dp, label = "corner")
    val shape = RoundedCornerShape(corner)

    Box(
        Modifier
            .padding(6.dp)
            .shadow(if (expanded) 16.dp else 0.dp, shape)
            .clip(shape)
            .background(Color.Black)
            .animateContentSize(spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
    ) {
        when (mode) {
            IslandMode.Collapsed -> CollapsedPill(
                media = media,
                clauwn = clauwn,
                onTap = {
                    onModeChange(
                        when {
                            clauwn !is ClauWnState.Idle -> IslandMode.ClauWn
                            message != null -> IslandMode.Message
                            media != null -> IslandMode.Media
                            else -> IslandMode.ClauWn
                        }
                    )
                },
                onLongPress = { onModeChange(IslandMode.ClauWn) },
            )

            IslandMode.Media -> MediaPanel(
                media = media,
                onClauWn = { onModeChange(IslandMode.ClauWn) },
                onCollapse = { onModeChange(IslandMode.Collapsed) },
                onOpenApp = onOpenApp,
            )

            IslandMode.Message -> if (message != null) {
                MessagePanel(
                    message = message,
                    onOpen = { onOpenMessage(message) },
                    onClose = { onModeChange(IslandMode.Collapsed) },
                )
            } else {
                CollapsedPill(media, clauwn, onTap = {}, onLongPress = { onModeChange(IslandMode.ClauWn) })
            }

            IslandMode.ClauWn -> ClauWnPanel(
                state = clauwn,
                hasMedia = media != null,
                onCapture = onCapture,
                onReset = onResetClauWn,
                onCopy = onCopy,
                onMedia = { onModeChange(IslandMode.Media) },
                onCollapse = { onModeChange(IslandMode.Collapsed) },
            )
        }
    }
}

// ---------- Pilule repliée : le trou de la caméra est au centre ----------

@Composable
private fun CollapsedPill(
    media: MediaState?,
    clauwn: ClauWnState,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val wide = media != null || clauwn !is ClauWnState.Idle

    Row(
        Modifier
            .height(36.dp)
            .width(if (wide) 196.dp else 112.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = { tap() }, onLongPress = { longPress() }) }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        when {
            clauwn is ClauWnState.Loading ->
                CircularProgressIndicator(Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
            clauwn is ClauWnState.Answer || clauwn is ClauWnState.Error ->
                Icon(Icons.Rounded.AutoAwesome, null, tint = Accent, modifier = Modifier.size(18.dp))
            media != null -> AlbumArt(media.art, 22.dp, CircleShape)
            else -> Spacer(Modifier.size(1.dp))
        }
        if (media != null) Equalizer(media.isPlaying) else Spacer(Modifier.size(1.dp))
    }
}

@Composable
private fun Equalizer(playing: Boolean, color: Color = Color.White) {
    val transition = rememberInfiniteTransition(label = "eq")
    Row(
        Modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(420, 300, 520, 360).forEachIndexed { i, ms ->
            val h by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(ms, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "bar$i",
            )
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight(if (playing) h else 0.25f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun AlbumArt(art: Bitmap?, size: Dp, shape: Shape) {
    val image = remember(art) { art?.asImageBitmap() }
    Box(
        Modifier.size(size).clip(shape).background(Raised),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = Muted, modifier = Modifier.size(size / 2))
        }
    }
}

// ---------- Panneau média ----------

@Composable
private fun MediaPanel(
    media: MediaState?,
    onClauWn: () -> Unit,
    onCollapse: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    Column(Modifier.width(344.dp).padding(16.dp)) {
        if (media == null) {
            Text("Rien en lecture", color = Muted)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable { onOpenApp(media.packageName) }) {
                AlbumArt(media.art, 56.dp, RoundedCornerShape(12.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    media.title, color = Color.White, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    media.artist, color = Muted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Equalizer(media.isPlaying, Accent)
        }
        Spacer(Modifier.height(8.dp))
        Progress(media)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClauWn) {
                Icon(Icons.Rounded.AutoAwesome, "ClauWn", tint = Accent)
            }
            IconButton(onClick = { MediaRepository.previous() }) {
                Icon(Icons.Rounded.SkipPrevious, "Précédent", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            FilledIconButton(
                onClick = { MediaRepository.playPause() },
                modifier = Modifier.size(56.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                ),
            ) {
                Icon(
                    if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (media.isPlaying) "Pause" else "Lecture",
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(onClick = { MediaRepository.next() }) {
                Icon(Icons.Rounded.SkipNext, "Suivant", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            IconButton(onClick = onCollapse) {
                Icon(Icons.Rounded.ExpandLess, "Réduire", tint = Muted)
            }
        }
    }
}

@Composable
private fun Progress(media: MediaState) {
    if (media.durationMs <= 0) return
    var pos by remember { mutableLongStateOf(media.livePosition()) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(media) {
        while (true) {
            pos = media.livePosition()
            delay(500)
        }
    }
    val fraction = dragging ?: (pos.toFloat() / media.durationMs).coerceIn(0f, 1f)
    Slider(
        value = fraction,
        onValueChange = { dragging = it },
        onValueChangeFinished = {
            dragging?.let { MediaRepository.seekTo((it * media.durationMs).toLong()) }
            dragging = null
        },
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.White,
            inactiveTrackColor = Color(0x33FFFFFF),
        ),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatTime(pos), color = Muted, fontSize = 11.sp)
        Text("-" + formatTime(media.durationMs - pos), color = Muted, fontSize = 11.sp)
    }
}

private fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

// ---------- Aperçu d'un message reçu ----------

@Composable
private fun MessagePanel(message: IncomingMessage, onOpen: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .width(344.dp)
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Photo du contact (ou icône de l'appli), avec la petite icône de l'appli en badge.
        Box(Modifier.size(46.dp)) {
            val main = message.avatar ?: message.appIcon
            BitmapCircle(main, 44.dp)
            if (message.avatar != null && message.appIcon != null) {
                Box(Modifier.align(Alignment.BottomEnd)) {
                    BitmapCircle(message.appIcon, 18.dp)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    message.sender, color = Color.White, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(message.appName, color = Muted, fontSize = 11.sp, maxLines = 1)
            }
            if (message.text.isNotEmpty()) {
                Text(
                    message.text, color = Color(0xFFDDDDDD), fontSize = 13.sp, lineHeight = 18.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Close, "Fermer", tint = Muted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun BitmapCircle(bitmap: Bitmap?, size: Dp) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    Box(
        Modifier.size(size).clip(CircleShape).background(Raised),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.ChatBubble, null, tint = Accent, modifier = Modifier.size(size / 2))
        }
    }
}

// ---------- Panneau ClauWn ----------

@Composable
private fun ClauWnPanel(
    state: ClauWnState,
    hasMedia: Boolean,
    onCapture: (region: Boolean, prompt: String) -> Unit,
    onReset: () -> Unit,
    onCopy: (String) -> Unit,
    onMedia: () -> Unit,
    onCollapse: () -> Unit,
) {
    var prompt by remember { mutableStateOf("") }

    Column(Modifier.width(344.dp).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("ClauWn", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (hasMedia) {
                IconButton(onClick = onMedia) { Icon(Icons.Rounded.MusicNote, "Média", tint = Muted) }
            }
            IconButton(onClick = onCollapse) { Icon(Icons.Rounded.ExpandLess, "Réduire", tint = Muted) }
        }
        Spacer(Modifier.height(4.dp))

        when (state) {
            is ClauWnState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(state.label, color = Muted)
            }

            is ClauWnState.Answer -> {
                Text(
                    state.text,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Copier", Icons.Rounded.ContentCopy) { onCopy(state.text) }
                    Pill("Nouvelle question", Icons.Rounded.Refresh) {
                        prompt = ""
                        onReset()
                    }
                }
            }

            is ClauWnState.Error -> {
                Text(state.message, color = Color(0xFFFF7A7A), fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Pill("Réessayer", Icons.Rounded.Refresh) { onReset() }
            }

            ClauWnState.Idle -> {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text("Demande quelque chose… (optionnel)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        cursorColor = Accent,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QUICK_PROMPTS.forEach { (label, text) ->
                        Pill(label, selected = prompt == text) { prompt = text }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onCapture(false, prompt) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    ) {
                        Icon(Icons.Rounded.Screenshot, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Écran")
                    }
                    Button(
                        onClick = { onCapture(true, prompt) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Raised, contentColor = Color.White),
                    ) {
                        Icon(Icons.Rounded.Crop, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sélection")
                    }
                }
            }
        }
    }
}

@Composable
internal fun Pill(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Accent else Raised)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}
