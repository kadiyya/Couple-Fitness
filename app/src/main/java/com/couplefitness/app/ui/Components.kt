package com.couplefitness.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.Curse
import com.couplefitness.app.ui.pixel.drawSprite
import com.couplefitness.app.ui.pixel.mascotSprite
import com.couplefitness.app.ui.theme.Retro
import com.couplefitness.app.ui.theme.rememberFrame

/**
 * The red "window" box: the mascot looks out of it, hands on the sill.
 * Background tint follows progress (gloomy → bright).
 */
@Composable
fun MascotBox(
    look: MascotLook,
    curse: Curse?,
    mood: Int,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    badge: String? = null,
    /** Emoji speech bubble (a friend's reaction), shown in the top-left corner. */
    bubble: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val frame = rememberFrame()
    // The whole tile (box + name) is the touch target.
    Column(
        modifier.width(size + 8.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(size)
                .border(3.dp, if (highlight) Retro.gold else Retro.red)
        ) {
            Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                val cell = this.size.minDimension / 24f
                val sky = when {
                    curse != null -> listOf(0xFF2B2D42L, 0xFF3A3D5CL)
                    mood == 2 -> listOf(0xFF4CC9F0L, 0xFF90E0EFL)
                    mood == 1 -> listOf(0xFF5E60CEL, 0xFF7400B8L)
                    else -> listOf(0xFF3A3D5CL, 0xFF4A4E69L)
                }
                // Banded pixel sky
                for (i in 0 until 6) {
                    drawRect(
                        Color(if (i % 2 == 0) sky[0] else sky[1]).copy(alpha = 0.55f + i * 0.07f),
                        topLeft = Offset(0f, i * 4 * cell), size = Size(this.size.width, 4 * cell + 1),
                    )
                }
                drawSprite(mascotSprite(look, curse, mood, frame), Offset((this.size.width - 24 * cell) / 2, 0f), cell)
                // Window sill
                drawRect(Color(0xFF8D5524), topLeft = Offset(0f, 22.5f * cell), size = Size(this.size.width, 1.5f * cell))
                drawRect(Color(0xFF5C3A1E), topLeft = Offset(0f, 22.5f * cell), size = Size(this.size.width, 0.4f * cell))
            }
            if (bubble != null) {
                Text(
                    bubble,
                    Modifier.align(Alignment.TopStart).padding(2.dp).background(Color.White).border(2.dp, Retro.outline).padding(horizontal = 2.dp),
                    fontSize = 14.sp,
                )
            }
            if (badge != null) {
                Text(
                    badge,
                    Modifier.align(Alignment.TopEnd).background(Retro.outline).padding(horizontal = 3.dp),
                    color = Retro.gold, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = if (curse != null) Retro.red else Retro.ink,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.border(2.dp, Retro.outline).background(Retro.panel2).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(label, color = Retro.dim, fontSize = 10.sp)
    }
}

/** Blocky progress bar made of segments. */
@Composable
fun PixelBar(progress: Float, color: Color, modifier: Modifier = Modifier, segments: Int = 20) {
    val filled = (progress.coerceIn(0f, 1f) * segments).toInt()
    Row(modifier.height(10.dp).border(2.dp, Retro.outline).background(Retro.outline).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        repeat(segments) { i ->
            Box(Modifier.weight(1f).fillMaxHeight().background(if (i < filled) color else Retro.panel2))
        }
    }
}
