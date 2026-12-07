package com.couplefitness.app.ui.pixel

import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.Curse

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

/**
 * Builds one animation frame of a 24x24 mascot that looks out of its box, hands on the sill.
 * [frame] advances ~4 times a second.
 */
fun mascotSprite(look: MascotLook, curse: Curse?, mood: Int, frame: Int): Sprite {
    val s = Sprite(24, 24)
    val skin = MascotPalette.skins[look.skin.mod(MascotPalette.skins.size)]
    val hair = MascotPalette.hairs[look.hair.mod(MascotPalette.hairs.size)]
    val shirt = MascotPalette.shirts[look.shirt.mod(MascotPalette.shirts.size)]
    val fat = curse == Curse.FAT
    val sleepy = curse == Curse.SLEEPY
    val thirsty = curse == Curse.THIRSTY
    val sugar = curse == Curse.SUGAR

    // Vertical motion: happy jumps, sleepy nods slowly, others breathe.
    val dy = when {
        curse == null && mood == 2 -> intArrayOf(0, -1, -2, -1)[frame % 4]
        sleepy -> if ((frame / 4) % 2 == 0) 0 else 1
        fat -> if ((frame / 2) % 2 == 0) 0 else 1
        else -> if ((frame / 3) % 2 == 0) 0 else 1
    }
    val y0 = 4 + dy

    // Body (torso) – drawn first, the head overlaps it.
    val bodyX = if (fat) 2 else 5
    val bodyW = if (fat) 20 else 14
    s.rect(bodyX, y0 + 10, bodyW, 24 - (y0 + 10), shirt)
    if (fat) {
        // Belly that spills forward + jiggle.
        val r = if (frame % 2 == 0) 7 else 8
        s.disc(12, 22, r, darken(shirt))
        s.disc(12, 22, r - 1, lighten(shirt))
        s.set(12, 21, darken(shirt)) // belly button
        s.rect(0, y0 + 12, 2, 24 - (y0 + 12), shirt) // sides spill out of the box
        s.rect(22, y0 + 12, 2, 24 - (y0 + 12), shirt)
    }
    // Collar
    s.rect(11, y0 + 10, 2, 1, skin)

    // Head
    val hx = if (fat) 5 else 6
    val hw = if (fat) 14 else 12
    s.rect(hx, y0, hw, 10, skin)
    s.rect(hx + 1, y0 - 1, hw - 2, 1, skin)
    if (fat) {
        s.rect(hx - 1, y0 + 4, 1, 5, skin) // round cheeks
        s.rect(hx + hw, y0 + 4, 1, 5, skin)
        s.hline(9, y0 + 10, 6, darken(skin)) // double chin
    }

    // Hair
    when (look.hairStyle.mod(5)) {
        0 -> { s.rect(hx, y0 - 1, hw, 2, hair); s.rect(hx + 1, y0 - 2, hw - 2, 1, hair); s.set(hx, y0 + 2, hair); s.set(hx + hw - 1, y0 + 2, hair) }
        1 -> {
            s.rect(hx, y0 - 1, hw, 2, hair); s.rect(hx + 1, y0 - 2, hw - 2, 1, hair)
            s.rect(hx - 1, y0, 2, 11, hair); s.rect(hx + hw - 1, y0, 2, 11, hair)
        }
        2 -> {
            s.rect(hx, y0 - 1, hw, 2, hair)
            var x = hx; while (x < hx + hw) { s.set(x, y0 - 2, hair); s.set(x + 1, y0 - 3, hair); x += 3 }
        }
        3 -> { s.rect(hx, y0 - 1, hw, 2, hair); s.rect(hx + 1, y0 - 2, hw - 2, 1, hair); s.disc(12, y0 - 4, 2, hair) }
        4 -> { s.set(hx + 2, y0 + 1, lighten(skin)); s.set(hx + 3, y0 + 1, lighten(skin)) }
    }

    drawHat(s, look.hat, hx, hw, y0, frame)

    // Eyes
    val ey = y0 + 4
    val blink = frame % 14 == 0 || frame % 14 == 1 && mood == 0
    when {
        sleepy -> {
            s.hline(8, ey + 1, 2, P.OUT); s.hline(14, ey + 1, 2, P.OUT)
            s.hline(8, ey + 2, 2, 0xFF8E7DBEL); s.hline(14, ey + 2, 2, 0xFF8E7DBEL) // eye bags
        }
        blink -> { s.hline(8, ey + 1, 2, P.OUT); s.hline(14, ey + 1, 2, P.OUT) }
        sugar -> { // wide hyper eyes
            s.rect(8, ey, 2, 2, P.WHITE); s.rect(14, ey, 2, 2, P.WHITE)
            s.set(8 + frame % 2, ey + 1, P.OUT); s.set(14 + frame % 2, ey + 1, P.OUT)
        }
        else -> {
            s.rect(8, ey, 2, 2, P.OUT); s.rect(14, ey, 2, 2, P.OUT)
            s.set(8, ey, P.WHITE); s.set(14, ey, P.WHITE)
        }
    }
    // Brows for sad mood
    if (mood == 0 && curse == null) { s.set(8, ey - 1, P.OUT); s.set(15, ey - 1, P.OUT) }

    drawGlasses(s, look.glasses, ey, frame)

    // Mouth
    val my = y0 + 7
    when {
        thirsty -> { s.hline(10, my, 4, 0xFFB5838DL); s.rect(11, my + 1, 2, 1 + frame % 2, P.PINK) } // tongue out
        sleepy -> if ((frame / 2) % 4 == 0) s.rect(11, my, 2, 2, P.DRED) else s.hline(11, my, 2, P.DRED) // yawn
        sugar -> { s.hline(10, my, 4, P.DRED); s.set(13, my + 1, 0xFF6F4E37L) } // chocolate smear
        fat -> { s.hline(10, my, 4, P.DRED) }
        mood == 2 -> { s.rect(10, my, 4, 2, P.DRED); s.hline(10, my, 4, P.WHITE) }
        mood == 1 -> { s.set(10, my, P.DRED); s.hline(11, my + 1, 2, P.DRED); s.set(13, my, P.DRED) }
        else -> { s.set(10, my + 1, P.DRED); s.hline(11, my, 2, P.DRED); s.set(13, my + 1, P.DRED) }
    }
    if (mood == 2 && curse == null || sugar) { s.set(7, ey + 2, 0xFFFF8FA3L); s.set(16, ey + 2, 0xFFFF8FA3L) }

    // Hands on the sill
    val lhx = if (fat) 3 else 6
    val rhx = if (fat) 18 else 15
    s.rect(lhx, 21, 3, 2, skin)
    val waving = curse == null && mood == 2 && (frame / 2) % 2 == 0
    if (waving) {
        s.rect(19, y0 + 2, 3, 3, skin); s.rect(19, y0 + 5, 2, 5, shirt)
    } else s.rect(rhx, 21, 3, 2, skin)

    val out = s.outlined()

    // Effects drawn after outline so they float.
    if (sleepy) {
        val zy = 6 - (frame % 6)
        drawZ(out, 19, zy + 2)
        if (frame % 6 > 2) drawZ(out, 21, zy - 1)
    }
    if (thirsty) {
        val dy2 = (frame % 5)
        out.set(20, 5 + dy2, P.CYAN); out.set(20, 6 + dy2, P.CYAN); out.set(19, 6 + dy2, P.CYAN)
        out.set(3, 8 + (frame + 2) % 5, P.CYAN)
    }
    if (sugar) { // donut in hand
        out.disc(18, 19, 2, P.PINK); out.set(18, 19, 0); out.set(17, 18, P.YELLOW); out.set(19, 20, P.CYAN)
    }
    if (mood == 2 && curse == null) {
        val sp = frame % 4
        sparkle(out, if (sp < 2) 2 else 21, if (sp < 2) 3 else 6)
        if (sp % 2 == 0) sparkle(out, 1, 15)
    }
    return out
}

/** Hats sit on top of the hair: [hx]/[hw] is the head box, [y0] its top row. */
private fun drawHat(s: Sprite, hat: Int, hx: Int, hw: Int, y0: Int, frame: Int) {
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
private fun drawGlasses(s: Sprite, glasses: Int, ey: Int, frame: Int) {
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

private fun drawZ(s: Sprite, x: Int, y: Int) {
    s.hline(x, y, 3, P.WHITE); s.set(x + 1, y + 1, P.WHITE); s.hline(x, y + 2, 3, P.WHITE)
}

private fun sparkle(s: Sprite, x: Int, y: Int) {
    s.set(x, y, P.YELLOW); s.set(x - 1, y, P.YELLOW); s.set(x + 1, y, P.YELLOW); s.set(x, y - 1, P.YELLOW); s.set(x, y + 1, P.YELLOW)
}

fun lighten(c: Long): Long = mix(c, 0xFFFFFFFFL, 0.3)
fun darken(c: Long): Long = mix(c, 0xFF000000L, 0.3)

fun mix(a: Long, b: Long, t: Double): Long {
    fun ch(v: Long, sh: Int) = ((v shr sh) and 0xFF).toInt()
    fun m(sh: Int) = (ch(a, sh) + (ch(b, sh) - ch(a, sh)) * t).toInt().coerceIn(0, 255).toLong()
    return 0xFF000000L or (m(16) shl 16) or (m(8) shl 8) or m(0)
}
