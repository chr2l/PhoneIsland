package com.maitre.island.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import android.graphics.Rect as AndroidRect

/** Plein écran façon "Entourer pour chercher" : on glisse le doigt pour choisir une zone. */
@Composable
fun SelectionScreen(
    shot: Bitmap,
    onCancel: () -> Unit,
    onFullScreen: () -> Unit,
    onConfirm: (AndroidRect) -> Unit,
) {
    val image = remember(shot) { shot.asImageBitmap() }
    var start by remember { mutableStateOf<Offset?>(null) }
    var end by remember { mutableStateOf<Offset?>(null) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    val s = start
    val e = end
    val selection = if (s != null && e != null) {
        Rect(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
    } else null

    /** Convertit la sélection (pixels de l'écran Compose) en pixels de la capture. */
    fun toBitmapRect(r: Rect): AndroidRect? {
        if (boxSize.width == 0 || boxSize.height == 0) return null
        val sx = shot.width / boxSize.width.toFloat()
        val sy = shot.height / boxSize.height.toFloat()
        val out = AndroidRect(
            (r.left * sx).toInt().coerceIn(0, shot.width),
            (r.top * sy).toInt().coerceIn(0, shot.height),
            (r.right * sx).toInt().coerceIn(0, shot.width),
            (r.bottom * sy).toInt().coerceIn(0, shot.height),
        )
        return out.takeIf { it.width() >= 16 && it.height() >= 16 }
    }

    val valid = selection?.let(::toBitmapRect)

    Box(Modifier.fillMaxSize().onSizeChanged { boxSize = it }) {
        Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start = it; end = it },
                        onDrag = { change, _ ->
                            change.consume()
                            end = change.position
                        },
                    )
                }
        ) {
            drawRect(Color.Black.copy(alpha = 0.5f))
            selection?.let {
                drawRect(Color.Transparent, it.topLeft, it.size, blendMode = BlendMode.Clear)
                drawRect(Accent, it.topLeft, it.size, style = Stroke(width = 3.dp.toPx()))
            }
        }

        Text(
            "Glisse le doigt pour entourer ce que tu veux montrer à ClauWn",
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 72.dp, start = 24.dp, end = 24.dp)
                .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(50))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .background(Color.Black, RoundedCornerShape(50))
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Pill("Annuler", Icons.Rounded.Close, onClick = onCancel)
            Pill("Écran entier", Icons.Rounded.Screenshot, onClick = onFullScreen)
            Pill("Envoyer", Icons.AutoMirrored.Rounded.Send, selected = valid != null) {
                valid?.let(onConfirm)
            }
        }
    }
}
