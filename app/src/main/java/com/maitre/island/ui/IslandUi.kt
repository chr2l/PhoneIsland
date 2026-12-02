package com.maitre.island.ui

import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.IslandStyle
import com.maitre.island.live.IslandAlert
import com.maitre.island.live.LiveKind
import com.maitre.island.live.LiveActivity
import com.maitre.island.live.LiveTap
import com.maitre.island.media.MediaRepository
import com.maitre.island.media.MediaState
import com.maitre.island.messages.IncomingMessage
import com.maitre.island.messages.MessageTap
import kotlinx.coroutines.delay
import kotlin.math.hypot

enum class IslandMode { Collapsed, Media, Message, Live, Alert }

/** Taille de la pilule repliée (à 100 %) et marge autour : sert aussi à la centrer sur la caméra. */
const val PILL_HEIGHT_DP = 36f
const val PILL_PADDING_DP = 6f
/** Largeur de la pilule au repos (rien en cours) : juste autour de la caméra. */
const val PILL_IDLE_DP = 96f
/** Largeur de la pilule « large » (musique, activité en direct) à 100 %. */
const val PILL_WIDE_DP = 196f
/** Taille de la fenêtre quand l'île est ouverte, à 100 % (panneaux de 344 dp + ombre). */
const val EXPANDED_WINDOW_W_DP = 380f
const val EXPANDED_WINDOW_H_DP = 340f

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
    message: IncomingMessage?,
    scale: Float,
    onOpenMessage: (IncomingMessage) -> Unit,
    onModeChange: (IslandMode) -> Unit,
    onOpenApp: (String) -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    live: LiveActivity? = null,
    alert: IslandAlert? = null,
    onLiveTap: (LiveActivity, LiveTap) -> Unit = { _, _ -> },
    cameraClearDp: Float = 28f,
    highlight: Boolean = false,
    onMessageTap: (IncomingMessage, MessageTap) -> Unit = { _, _ -> },
    style: IslandStyle = IslandStyle(),
    /** Plusieurs activités en même temps : laquelle est affichée (petits points en bas de la pilule). */
    slots: PillSlots = PillSlots(),
    showDots: Boolean = true,
    /** Deux activités ou plus : la suivante dans une petite bulle séparée à droite (comme sur iPhone). */
    showBubble: Boolean = false,
) {
    val expanded = mode != IslandMode.Collapsed
    val look = IslandLook(style)
    val round = style.roundPct.coerceIn(20, 100) / 100f
    val corner by animateDpAsState(
        if (expanded) (36 * scale * round).dp else (style.pillHeightDp * scale / 2f * round).dp,
        look.cornerSpec,
        label = "corner",
    )
    val shape = RoundedCornerShape(corner)
    // Réglages ouverts : contour toujours visible pour repérer l'île sur un fond noir.
    val borderWidth = if (highlight) 2.dp else look.borderWidth

    // Fond selon ce qui est affiché : couleur de l'île, couleur de l'image (pochette, photo), ou rien.
    val shownLive = live != null && (mode == IslandMode.Live || (mode == IslandMode.Collapsed))
    // Chaque activité a son propre fond (page ⚙), sinon l'ancien réglage par catégorie.
    val (bgMode, bgImage) = when {
        mode == IslandMode.Message && message != null -> {
            val source = com.maitre.island.messages.MessageSources.forPackage(message.packageName)?.id ?: "others"
            style.bgFor(com.maitre.island.BgItem.message(source), style.bgMessage) to (message.avatar ?: message.appIcon)
        }
        mode == IslandMode.Alert -> (alert?.let {
            style.bgFor(com.maitre.island.BgItem.live(com.maitre.island.live.LiveFeature.of(it.kind).key), 0)
        } ?: 0) to null
        shownLive && live != null -> style.bgFor(
            com.maitre.island.BgItem.live(com.maitre.island.live.LiveReader.featureOf(live).key),
            if (live.kind == LiveKind.Call) style.bgCall else style.bgLive,
        ) to live.image
        (mode == IslandMode.Media || mode == IslandMode.Collapsed) && media != null ->
            style.bgFor(com.maitre.island.BgItem.MUSIC, style.bgMusic) to media.art
        else -> 0 to null
    }
    val imageColor = remember(bgImage) { dominantColor(bgImage) }
    val bg by animateColorAsState(look.backgroundFor(bgMode, imageColor), tween(400), label = "bg")

    CompositionLocalProvider(LocalIslandAccent provides look.accent, LocalIslandStyle provides style) {
    Box(contentAlignment = Alignment.TopCenter) {
    Box(
        Modifier
            .padding(PILL_PADDING_DP.dp)
            .then(
                if (style.glow) Modifier.shadow(if (expanded) 18.dp else 10.dp, shape, ambientColor = look.accent, spotColor = look.accent)
                else Modifier.shadow(if (expanded && bg.alpha > 0.5f) 16.dp else 0.dp, shape)
            )
            .clip(shape)
            .background(bg)
            .then(if (borderWidth > 0.dp) Modifier.border(borderWidth, look.accent, shape) else Modifier)
            // Toucher l'île elle-même ne la referme pas (seulement la zone vide autour).
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
      // Morphing façon « capsule » : la forme noire s'étire avec un ressort doux,
      // l'ancien contenu s'efface vite et le nouveau apparaît en fondu + léger zoom.
      // Curseur « Taille » : tout le contenu de l'île (pilule ET panneaux ouverts) est mis à l'échelle.
      val base = LocalDensity.current
      CompositionLocalProvider(LocalDensity provides Density(base.density * scale, base.fontScale)) {
      AnimatedContent(
        targetState = mode,
        transitionSpec = { with(look) { transition() } },
        contentAlignment = Alignment.TopCenter,
        label = "island",
      ) { target ->
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Île ouverte : on laisse le trou de la caméra au-dessus du contenu, avec une petite info à sa droite.
        if (target != IslandMode.Collapsed) {
            CameraSideRow(target, ((cameraClearDp - 12f * scale) / scale).coerceAtLeast(0f), media, message, live)
        }
        when (target) {
            IslandMode.Collapsed -> CollapsedPill(
                media = media,
                scale = 1f, // déjà appliqué via LocalDensity
                onTap = {
                    when {
                        message != null -> onModeChange(IslandMode.Message)
                        live != null -> onModeChange(IslandMode.Live)
                        media != null -> onModeChange(IslandMode.Media)
                    }
                },
                onDrag = onDrag,
                onDragEnd = onDragEnd,
                live = live,
                slots = slots,
                showDots = showDots,
            )

            IslandMode.Live -> if (live != null) {
                LivePanel(live, onTap = { onLiveTap(live, it) }, onClose = { onModeChange(IslandMode.Collapsed) })
            } else {
                CollapsedPill(media, 1f, onTap = {}, onDrag = onDrag, onDragEnd = onDragEnd)
            }

            IslandMode.Alert -> if (alert != null) {
                AlertPanel(alert, onClose = { onModeChange(IslandMode.Collapsed) })
            } else {
                CollapsedPill(media, 1f, onTap = {}, onDrag = onDrag, onDragEnd = onDragEnd, live = live)
            }

            IslandMode.Media -> MediaPanel(
                media = media,
                onCollapse = { onModeChange(IslandMode.Collapsed) },
                onOpenApp = onOpenApp,
            )

            IslandMode.Message -> if (message != null) {
                MessagePanel(
                    message = message,
                    onOpen = { onOpenMessage(message) },
                    onClose = { onModeChange(IslandMode.Collapsed) },
                    onTap = { onMessageTap(message, it) },
                )
            } else {
                CollapsedPill(media, 1f, onTap = {}, onDrag = onDrag, onDragEnd = onDragEnd)
            }
        }
      }
      }
      }
    }
    // Petite bulle séparée : posée à droite de la pilule sans la décaler (elle reste centrée sur la caméra).
    AnimatedVisibility(
        visible = showBubble && !expanded && slots.count > 1,
        enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 400f), initialScale = 0.4f),
        exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.4f),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .offset(x = ((style.wideWidthDp / 2f + BUBBLE_GAP_DP + style.pillHeightDp / 2f) * scale).dp),
    ) {
        val size = (style.pillHeightDp * scale).dp
        Box(
            Modifier
                .padding(PILL_PADDING_DP.dp)
                .size(size)
                .clip(CircleShape)
                .background(look.backgroundFor(0, null)),
            contentAlignment = Alignment.Center,
        ) {
            val next = slots.next
            when {
                next != null -> LiveBubbleContent(next, size * 0.62f)
                slots.nextIsMedia && media != null -> AlbumArt(media.art, size * 0.72f, CircleShape)
            }
        }
    }
    }
    }
}

/** Écart entre la pilule et la petite bulle de la deuxième activité. */
const val BUBBLE_GAP_DP = 6f

// ---------- Pilule repliée : le trou de la caméra est au centre ----------

/**
 * Touche courte = ouvrir. Appui long puis glisser = déplacer la pilule.
 * On lit les coordonnées de l'écran (rawX/rawY) car la fenêtre bouge sous le doigt.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CollapsedPill(
    media: MediaState?,
    scale: Float,
    onTap: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    live: LiveActivity? = null,
    slots: PillSlots = PillSlots(),
    showDots: Boolean = false,
) {
    val tap by rememberUpdatedState(onTap)
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val haptic = LocalHapticFeedback.current
    val wide = media != null || live != null
    val gesture = remember { PillGesture() }

    Box(
        Modifier
            .height((LocalIslandStyle.current.pillHeightDp * scale).dp)
            .width(((if (wide) LocalIslandStyle.current.wideWidthDp else LocalIslandStyle.current.idleWidthDp) * scale).dp)
            .pointerInteropFilter { ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> gesture.down(ev)
                    MotionEvent.ACTION_MOVE -> {
                        if (!gesture.dragging && gesture.heldLongEnough(ev)) {
                            gesture.dragging = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        if (gesture.dragging) drag(ev.rawX - gesture.startX, ev.rawY - gesture.startY)
                        else if (gesture.movedTooMuch(ev)) gesture.cancelled = true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (gesture.dragging) dragEnd()
                        else if (!gesture.cancelled && !gesture.heldLongEnough(ev)) tap()
                        gesture.reset()
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (gesture.dragging) dragEnd()
                        gesture.reset()
                    }
                }
                true
            },
    ) {
        // Glisser d'une activité à l'autre : l'ancienne part sur le côté, la nouvelle arrive de l'autre.
        // contentKey = la clé seule : un minuteur qui avance ne relance pas l'animation.
        AnimatedContent(
            targetState = PillPage(slots.key, slots.dir, live, media),
            contentKey = { it.key },
            transitionSpec = {
                val d = targetState.dir
                (slideInHorizontally(tween(260)) { w -> d * w / 3 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { w -> -d * w / 3 } + fadeOut(tween(160)))
            },
            label = "pillPage",
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = (8 * scale).dp)
                    // Activité sans nouvelles depuis un moment : grisée, comme sur iPhone.
                    .alpha(if (page.live?.stale == true) 0.45f else 1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (page.live != null) {
                    // Appel, minuteur, Maps… passent avant la musique (sauf si on a glissé dessus).
                    LivePillContent(page.live, scale)
                } else if (page.media != null) {
                    AlbumArt(page.media.art, (22 * scale).dp, CircleShape)
                    Equalizer(page.media.isPlaying)
                }
            }
        }
        if (showDots && slots.count > 1) {
            PageDots(slots.count, slots.index, Modifier.align(Alignment.BottomCenter).padding(bottom = (3 * scale).dp))
        }
    }
}

/** Ce qu'affiche la pilule repliée à un instant donné. */
private data class PillPage(val key: String, val dir: Int, val live: LiveActivity?, val media: MediaState?)

/** Petits points discrets : combien d'activités tournent, et laquelle est affichée (le trait allongé). */
@Composable
private fun PageDots(count: Int, index: Int, modifier: Modifier = Modifier) {
    val n = count.coerceAtMost(5)
    val current = index.coerceAtMost(n - 1)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { i ->
            val active = i == current
            val w by animateDpAsState(if (active) 9.dp else 3.dp, tween(220), label = "dot$i")
            Box(
                Modifier
                    .height(3.dp)
                    .width(w)
                    .clip(CircleShape)
                    .background(if (active) LocalIslandAccent.current else Color.White.copy(alpha = 0.35f))
            )
        }
    }
}

/** État d'un appui sur la pilule. */
private class PillGesture {
    var startX = 0f
    var startY = 0f
    var downAt = 0L
    var dragging = false
    var cancelled = false

    fun down(ev: MotionEvent) {
        reset()
        startX = ev.rawX
        startY = ev.rawY
        downAt = ev.eventTime
    }

    /** Doigt resté appuyé assez longtemps, sans trop bouger avant : on passe en déplacement. */
    fun heldLongEnough(ev: MotionEvent) =
        !cancelled && ev.eventTime - downAt >= ViewConfiguration.getLongPressTimeout()

    fun movedTooMuch(ev: MotionEvent) = hypot(ev.rawX - startX, ev.rawY - startY) > 32f

    fun reset() {
        dragging = false
        cancelled = false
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
    onCollapse: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    Column(Modifier.width(panelWidth()).padding(horizontal = 16.dp, vertical = panelPadV() + 4.dp)) {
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
            // Pas de doublon : si les barres sont déjà à côté de la caméra, on ne les remet pas ici.
            if (!musicBarsBesideCamera()) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.padding(end = 6.dp)) { Equalizer(media.isPlaying, LocalIslandAccent.current) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Progress(media)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { MediaRepository.previous() }) {
                Icon(Icons.Rounded.SkipPrevious, "Précédent", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            BigButton(
                if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (media.isPlaying) "Pause" else "Lecture",
                container = Color.White,
                content = Color.Black,
            ) { MediaRepository.playPause() }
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
    SeekBar(
        fraction = fraction,
        color = Color.White,
        onDrag = { dragging = it },
        onDone = {
            dragging?.let {
                val target = (it * media.durationMs).toLong()
                MediaRepository.seekTo(target)
                pos = target
            }
            dragging = null
        },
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
private fun MessagePanel(
    message: IncomingMessage,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onTap: (MessageTap) -> Unit,
) {
  Column(Modifier.width(panelWidth())) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = panelPadV()),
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
    // Actions rapides : réponses en un geste (envoyées tout de suite), puis J'aime, Archiver…
    val replies = message.quickReply?.suggestions.orEmpty()
    if (replies.isNotEmpty() || message.actions.isNotEmpty() || message.otp != null) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, bottom = panelPadV()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Code de vérification : on montre les chiffres seulement si le texte du message est affiché.
            message.otp?.let { code ->
                val label = if (message.text.contains(code.take(3))) "Copier $code" else "Copier le code"
                Chip(label, LocalIslandAccent.current) { onTap(MessageTap.CopyCode(code)) }
            }
            replies.forEach { r -> Chip(r, LocalIslandAccent.current) { onTap(MessageTap.Reply(r)) } }
            message.actions.forEach { a -> Chip(a.label, Color.White) { onTap(MessageTap.Action(a)) } }
        }
    }
  }
}

@Composable
private fun Chip(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 13.sp, maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Raised)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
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
