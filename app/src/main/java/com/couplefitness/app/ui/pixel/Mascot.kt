package com.couplefitness.app.ui.pixel

import com.couplefitness.app.data.MascotLook

object MascotPalette {
    val skins = listOf(0xFFFFDBACL, 0xFFF1C27DL, 0xFFE0AC69L, 0xFFC68642L, 0xFF8D5524L)
    val hairs = listOf(0xFF2B1D0EL, 0xFF6A4E23L, 0xFFD4A017L, 0xFFB7410EL, 0xFFBFC0C0L, 0xFF7B2CBFL)
    val hairStyles = listOf("Kısa", "Uzun", "Diken", "Topuz", "Kel")
    val shirts = listOf(P.RED, P.BLUE, P.GREEN, P.ORANGE, P.PURPLE, P.PINK, 0xFF333344L)
}

/**
 * Mood by today's progress: 0 = sad (0–1 tasks), 1 = fine (2–3), 2 = great (all 4).
 */
fun moodFor(doneCount: Int) = when {
    doneCount >= 4 -> 2
    doneCount >= 2 -> 1
    else -> 0
}

/** Hats sit on top of the hair: [hx]/[hw] is the head box, [y0] its top row. */
internal fun drawHat(s: Sprite, hat: Int, hx: Int, hw: Int, y0: Int, frame: Int) {
    when (hat) {
        1 -> { // sports cap with a brim
            s.rect(hx, y0 - 3, hw, 3, P.RED); s.rect(hx + 1, y0 - 4, hw - 2, 1, P.RED)
            s.rect(hx + hw - 3, y0 - 1, 6, 1, P.DRED); s.set(hx + hw / 2, y0 - 3, P.WHITE)
        }
        2 -> { // sweatband
            s.rect(hx, y0 + 1, hw, 2, P.WHITE)
            var x = hx + 1; while (x < hx + hw) { s.set(x, y0 + 1, P.RED); x += 3 }
        }
        3 -> { // beanie with a bobbing pom-pom
            s.rect(hx, y0 - 3, hw, 4, P.BLUE); s.rect(hx + 1, y0 - 4, hw - 2, 1, P.BLUE)
            s.hline(hx, y0 + 1, hw, P.DBLUE)
            s.disc(hx + hw / 2, y0 - 6 + (frame / 2) % 2, 1, P.WHITE)
        }
        4 -> { // viking helmet
            s.rect(hx, y0 - 3, hw, 4, P.GREY); s.rect(hx + 1, y0 - 4, hw - 2, 1, P.GREY)
            s.hline(hx, y0 + 1, hw, P.DGREY); s.vline(hx + hw / 2, y0 - 4, 5, P.LGREY)
            for (side in listOf(hx - 1, hx + hw)) {
                val dir = if (side < hx) -1 else 1
                s.set(side, y0 - 2, P.WHITE); s.set(side + dir, y0 - 3, P.WHITE); s.set(side + dir, y0 - 4, P.WHITE); s.set(side + dir * 2, y0 - 5, P.WHITE)
            }
        }
        5 -> { // golden crown with a sparkling jewel
            s.rect(hx + 1, y0 - 3, hw - 2, 3, P.GOLD)
            var x = hx + 1; while (x < hx + hw - 1) { s.set(x, y0 - 4, P.GOLD); x += 3 }
            s.set(hx + hw / 2, y0 - 2, if (frame % 4 == 0) P.WHITE else P.RED)
        }
    }
}

/** Glasses over the eye row [ey] (eyes are at x 8-9 and 14-15). */
internal fun drawGlasses(s0: Sprite, glasses: Int, ey: Int, frame: Int, dx: Int = 0) {
    val s = Shifted(s0, dx)
    when (glasses) {
        1 -> { // sunglasses
            s.rect(7, ey, 4, 2, P.BLACK); s.rect(13, ey, 4, 2, P.BLACK); s.hline(11, ey, 2, P.BLACK)
            s.set(if (frame % 6 < 3) 8 else 14, ey, P.WHITE)
        }
        2 -> { // thick frames
            for (x0 in listOf(7, 13)) {
                s.hline(x0, ey - 1, 4, P.BROWN); s.hline(x0, ey + 2, 4, P.BROWN)
                s.vline(x0, ey, 2, P.BROWN); s.vline(x0 + 3, ey, 2, P.BROWN)
            }
            s.hline(11, ey, 2, P.BROWN)
        }
        3 -> { // 8-bit shades
            s.hline(6, ey, 12, P.BLACK)
            s.rect(7, ey + 1, 3, 1, P.BLACK); s.rect(14, ey + 1, 3, 1, P.BLACK)
            s.set(7, ey, P.WHITE); s.set(14, ey, P.WHITE)
        }
    }
}

fun lighten(c: Long): Long = mix(c, 0xFFFFFFFFL, 0.3)
fun darken(c: Long): Long = mix(c, 0xFF000000L, 0.3)

fun mix(a: Long, b: Long, t: Double): Long {
    fun ch(v: Long, sh: Int) = ((v shr sh) and 0xFF).toInt()
    fun m(sh: Int) = (ch(a, sh) + (ch(b, sh) - ch(a, sh)) * t).toInt().coerceIn(0, 255).toLong()
    return 0xFF000000L or (m(16) shl 16) or (m(8) shl 8) or m(0)
}

/** Draws through an x offset (lets the 24px window mascot's glasses fit the 32px figure). */
private class Shifted(val s: Sprite, val dx: Int) {
    fun set(x: Int, y: Int, c: Long) = s.set(x + dx, y, c)
    fun rect(x: Int, y: Int, w: Int, h: Int, c: Long) = s.rect(x + dx, y, w, h, c)
    fun hline(x: Int, y: Int, w: Int, c: Long) = s.hline(x + dx, y, w, c)
    fun vline(x: Int, y: Int, h: Int, c: Long) = s.vline(x + dx, y, h, c)
}
