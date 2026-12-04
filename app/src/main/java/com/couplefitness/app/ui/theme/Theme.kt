package com.couplefitness.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

object Retro {
    val bg = Color(0xFF1B1B2F)
    val panel = Color(0xFF26264A)
    val panel2 = Color(0xFF32325D)
    val ink = Color(0xFFF2E9E4)
    val dim = Color(0xFFA8A6C9)
    val red = Color(0xFFE63946)
    val blue = Color(0xFF4895EF)
    val green = Color(0xFF2EC4B6)
    val gold = Color(0xFFFFB703)
    val outline = Color(0xFF0B0B12)
}

private val Mono = FontFamily.Monospace

private val typography = Typography().let { t ->
    fun TextStyle.m() = copy(fontFamily = Mono)
    Typography(
        displayLarge = t.displayLarge.m(), displayMedium = t.displayMedium.m(), displaySmall = t.displaySmall.m(),
        headlineLarge = t.headlineLarge.m(), headlineMedium = t.headlineMedium.m(), headlineSmall = t.headlineSmall.m().copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.m().copy(fontWeight = FontWeight.Bold), titleMedium = t.titleMedium.m().copy(fontWeight = FontWeight.Bold), titleSmall = t.titleSmall.m(),
        bodyLarge = t.bodyLarge.m(), bodyMedium = t.bodyMedium.m(), bodySmall = t.bodySmall.m(),
        labelLarge = t.labelLarge.m(), labelMedium = t.labelMedium.m(), labelSmall = t.labelSmall.m(),
    )
}

@Composable
fun RetroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Retro.gold, onPrimary = Retro.outline,
            secondary = Retro.green, onSecondary = Retro.outline,
            tertiary = Retro.blue,
            background = Retro.bg, onBackground = Retro.ink,
            surface = Retro.panel, onSurface = Retro.ink,
            surfaceVariant = Retro.panel2, onSurfaceVariant = Retro.dim,
            surfaceContainer = Retro.panel, surfaceContainerHigh = Retro.panel2, surfaceContainerHighest = Retro.panel2,
            error = Retro.red,
        ),
        typography = typography,
        shapes = RoundedCornerShape(0.dp).let { sq ->
            Shapes(extraSmall = sq, small = sq, medium = sq, large = sq, extraLarge = sq)
        },
        content = content,
    )
}

/** Chunky 8-bit panel: flat fill, hard 3dp border, offset "shadow". */
@Composable
fun PixelPanel(
    modifier: Modifier = Modifier,
    color: Color = Retro.panel,
    border: Color = Retro.outline,
    borderWidth: Dp = 3.dp,
    padding: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .border(BorderStroke(borderWidth, border), RectangleShape)
            .background(color)
            .padding(borderWidth + padding),
        content = content,
    )
}

/** Animation frame counter shared by all mascots; null disables animation (tests, previews). */
val LocalAnimate = staticCompositionLocalOf { true }

@Composable
fun rememberFrame(periodMs: Long = 220): Int {
    if (!LocalAnimate.current) return 2
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(periodMs); frame++ } }
    return frame
}

val PixelText = TextStyle(fontFamily = Mono, fontSize = 12.sp, color = Retro.ink)
