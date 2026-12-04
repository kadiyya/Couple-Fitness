package com.couplefitness.app.ui.pixel

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/** A tiny ARGB pixel image. 0 = transparent. */
class Sprite(val w: Int, val h: Int) {
    val px = LongArray(w * h)

    operator fun get(x: Int, y: Int): Long = if (x in 0 until w && y in 0 until h) px[y * w + x] else 0L

    fun set(x: Int, y: Int, c: Long) {
        if (x in 0 until w && y in 0 until h) px[y * w + x] = c
    }

    fun rect(x: Int, y: Int, rw: Int, rh: Int, c: Long) {
        for (yy in y until y + rh) for (xx in x until x + rw) set(xx, yy, c)
    }

    /** Filled rect with a 1px outline. */
    fun box(x: Int, y: Int, rw: Int, rh: Int, fill: Long, outline: Long = P.OUT) {
        rect(x, y, rw, rh, outline)
        if (rw > 2 && rh > 2) rect(x + 1, y + 1, rw - 2, rh - 2, fill)
    }

    fun hline(x: Int, y: Int, len: Int, c: Long) = rect(x, y, len, 1, c)
    fun vline(x: Int, y: Int, len: Int, c: Long) = rect(x, y, 1, len, c)

    fun line(x0: Int, y0: Int, x1: Int, y1: Int, c: Long) {
        var x = x0; var y = y0
        val dx = kotlin.math.abs(x1 - x0); val dy = -kotlin.math.abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1; val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            set(x, y, c)
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x += sx }
            if (e2 <= dx) { err += dx; y += sy }
        }
    }

    fun disc(cx: Int, cy: Int, r: Int, c: Long) {
        for (yy in -r..r) for (xx in -r..r) if (xx * xx + yy * yy <= r * r + r / 2) set(cx + xx, cy + yy, c)
    }

    /** Adds a dark outline around every opaque pixel (on transparent neighbours). */
    fun outlined(c: Long = P.OUT): Sprite {
        val out = Sprite(w, h)
        for (i in px.indices) out.px[i] = px[i]
        for (y in 0 until h) for (x in 0 until w) {
            if (this[x, y] != 0L) continue
            val n = this[x - 1, y] != 0L || this[x + 1, y] != 0L || this[x, y - 1] != 0L || this[x, y + 1] != 0L
            if (n) out.set(x, y, c)
        }
        return out
    }
}

fun sprite(w: Int, h: Int, block: Sprite.() -> Unit): Sprite = Sprite(w, h).apply(block)

/** Shared 8-bit palette. */
object P {
    const val OUT = 0xFF1B1B2FL
    const val DGREY = 0xFF4A4E69L
    const val GREY = 0xFF9A8C98L
    const val LGREY = 0xFFC9CCD5L
    const val WHITE = 0xFFF2E9E4L
    const val RED = 0xFFE63946L
    const val DRED = 0xFF9D0208L
    const val BLUE = 0xFF457B9DL
    const val DBLUE = 0xFF1D3557L
    const val CYAN = 0xFF4CC9F0L
    const val YELLOW = 0xFFFFD166L
    const val ORANGE = 0xFFF77F00L
    const val BROWN = 0xFF8D5524L
    const val DBROWN = 0xFF5C3A1EL
    const val GREEN = 0xFF2A9D8FL
    const val LGREEN = 0xFF80ED99L
    const val DGREEN = 0xFF1B4332L
    const val PURPLE = 0xFF7B2CBFL
    const val PINK = 0xFFFF70A6L
    const val SILVER = 0xFFDDE1E4L
    const val GOLD = 0xFFFFB703L
    const val BLACK = 0xFF0B0B12L
}

/** Draws [sprite] scaled to fill a [cell]-sized pixel grid starting at [origin]. */
fun DrawScope.drawSprite(sprite: Sprite, origin: Offset, cell: Float, alpha: Float = 1f) {
    for (y in 0 until sprite.h) for (x in 0 until sprite.w) {
        val c = sprite[x, y]
        if (c == 0L) continue
        drawRect(
            color = Color(c.toInt()).copy(alpha = alpha),
            topLeft = Offset(origin.x + x * cell, origin.y + y * cell),
            size = Size(cell + 0.6f, cell + 0.6f),
        )
    }
}

@Composable
fun SpriteImage(sprite: Sprite, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cell = minOf(size.width / sprite.w, size.height / sprite.h)
        val ox = (size.width - cell * sprite.w) / 2
        val oy = (size.height - cell * sprite.h) / 2
        drawSprite(sprite, Offset(ox, oy), cell)
    }
}
