package com.couplefitness.app.ui.pixel

import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.Curse
import kotlin.math.sin

/**
 * Renders a little world around a mascot into [out]: a parallax park (sky by time of day, drifting clouds,
 * hills, trees, a path) or a bedroom for sleeping. Moving activities scroll the world past the character.
 */
fun renderScene(out: Sprite, look: MascotLook, curse: Curse?, act: Activity, frame: Int, seed: Int, hour: Int) {
    if (act == Activity.SLEEP) { bedroom(out, look, frame, hour); return }
    val w = out.w; val h = out.h
    val ground = h - 11
    val scroll = frame * act.moving

    sky(out, hour, ground, frame, seed)
    // Distant hills (slow parallax).
    val hill = if (hour in 7..18) 0xFF52B788L else 0xFF2D6A4FL
    val hillDark = darken(hill)
    for (x in 0 until w) {
        val wx = x + scroll * 0.25 + seed * 13
        val top = ground - 6 - (4 * sin(wx / 9.0) + 3 * sin(wx / 4.3 + 1)).toInt()
        for (y in top until ground) out.set(x, y, if (y < top + 2) hill else hillDark)
    }
    // Trees (mid parallax).
    val treeGap = 26
    val tOff = (scroll * 0.6).toInt() + seed * 7
    var tx = -(tOff % treeGap) - treeGap
    while (tx < w + treeGap) {
        val idx = Math.floorDiv(tx + tOff, treeGap)
        tree(out, tx, ground, Math.floorMod(idx * 31 + seed, 3), hour)
        tx += treeGap
    }
    // Ground: grass, path, flowers and tufts scroll at full speed.
    val grass = if (hour in 7..18) 0xFF6A994EL else 0xFF386641L
    val grassD = darken(grass)
    out.rect(0, ground, w, h - ground, grass)
    val pathTop = ground + 4
    out.rect(0, pathTop, w, 4, 0xFFD4A373L); out.hline(0, pathTop, w, 0xFFBC8A5FL)
    val gOff = scroll.toInt() + seed * 5
    for (x in 0 until w) {
        val wx = x + gOff
        if (Math.floorMod(wx, 7) == 0) out.set(x, ground + 1, grassD)
        if (Math.floorMod(wx * 13, 23) == 0) { out.set(x, ground + 2, grassD); out.set(x + 1, ground + 1, grassD) }
        if (Math.floorMod(wx, 19) == 3) { out.set(x, ground + 2, if (Math.floorMod(wx, 38) == 3) P.YELLOW else P.PINK); out.set(x, ground + 3, P.DGREEN) }
        if (Math.floorMod(wx, 11) == 5) out.set(x, pathTop + 2, 0xFFBC8A5FL)
        if (Math.floorMod(wx, 17) == 9) out.set(x, h - 2, grassD)
    }

    // Raincloud for a bad mood.
    val cx = w / 2 - CHAR_W / 2
    val feetY = pathTop + 2
    if (act == Activity.SAD || act == Activity.PANT && curse == Curse.THIRSTY && frame % 16 < 8) rainCloud(out, w / 2, feetY - 40, frame)

    // Shadow + character.
    val pose = poseFor(act, frame)
    val airborne = pose.bob < 0 && !pose.feetFixed
    out.rect(w / 2 - (if (airborne) 4 else 6), feetY, if (airborne) 8 else 12, 1, withAlpha(P.BLACK, 70).let { blend(out[w / 2, feetY], it) })
    val ch = Characters.get(look, curse == Curse.FAT, pose, frame)
    out.blit(ch, cx, feetY - CHAR_H + 1)

    effects(out, act, frame, w / 2, feetY, curse)
}

private fun sky(out: Sprite, hour: Int, ground: Int, frame: Int, seed: Int) {
    val w = out.w
    val bands: List<Long> = when (hour) {
        in 7..16 -> listOf(0xFF48CAE4L, 0xFF6DD3E8L, 0xFF90E0EFL, 0xFFADE8F4L)
        in 17..19, in 5..6 -> listOf(0xFF5E548EL, 0xFFB56576L, 0xFFE56B6FL, 0xFFF4A261L)
        else -> listOf(0xFF0B132BL, 0xFF1C2541L, 0xFF22304FL, 0xFF3A506BL)
    }
    val bandH = (ground + bands.size - 1) / bands.size
    for (y in 0 until ground) {
        val i = (y / bandH).coerceAtMost(bands.size - 1)
        // Dither the band edges.
        val edge = y % bandH == 0 && i > 0
        for (x in 0 until w) out.set(x, y, if (edge && x % 2 == 0) bands[i - 1] else bands[i])
    }
    val night = hour !in 5..19
    if (night) {
        for (i in 0 until w / 6) {
            val sx = Math.floorMod(i * 37 + seed * 11, w); val sy = Math.floorMod(i * 17 + seed, ground - 8)
            if ((frame / 3 + i) % 7 != 0) out.set(sx, sy, if (i % 3 == 0) P.YELLOW else P.WHITE)
        }
        out.disc(w - 14, 8, 4, 0xFFFFF3B0L); out.disc(w - 12, 7, 3, bands[0]) // crescent moon
    } else {
        val sun = if (hour in 17..19 || hour in 5..6) 0xFFFFB703L else 0xFFFFE066L
        out.disc(w - 16, 9, 5, sun); out.disc(w - 17, 8, 2, lighten(sun))
        if ((frame / 4) % 2 == 0) { out.set(w - 16, 2, sun); out.set(w - 23, 9, sun); out.set(w - 9, 9, sun) }
    }
    // Clouds drift on their own.
    val cloud = if (night) 0xFF3A506BL else P.WHITE
    for (i in 0 until 3) {
        val span = w + 40
        val x = Math.floorMod((i * 53 + seed * 29 + frame / (2 + i)), span) - 20
        val y = 5 + i * 6 + (seed + i) % 3
        out.disc(x, y, 3, cloud); out.disc(x + 4, y - 1, 4, cloud); out.disc(x + 9, y, 3, cloud)
        out.hline(x - 2, y + 3, 14, darken(cloud).let { if (night) cloud else 0xFFD8E2DCL })
    }
    // A pair of birds flapping across.
    if (!night) {
        val bx = Math.floorMod(frame + seed * 41, w + 30) - 10
        for ((dx, dy) in listOf(0 to 0, 7 to 3)) {
            val x = w - bx + dx; val y = 14 + dy + (seed % 4)
            val up = (frame / 2 + dx) % 2 == 0
            out.set(x, y, P.OUT); out.set(x - 1, y + (if (up) -1 else 1), P.OUT); out.set(x + 1, y + (if (up) -1 else 1), P.OUT)
        }
    }
}

private fun tree(out: Sprite, x: Int, ground: Int, kind: Int, hour: Int) {
    val day = hour in 7..18
    val leaf = if (day) 0xFF2D6A4FL else 0xFF1B4332L
    val leafL = if (day) 0xFF40916CL else 0xFF2D6A4FL
    val trunk = P.DBROWN
    when (kind) {
        0 -> { // round oak
            out.rect(x + 6, ground - 8, 3, 8, trunk)
            out.disc(x + 7, ground - 14, 7, leaf); out.disc(x + 5, ground - 16, 4, leafL); out.set(x + 10, ground - 12, P.RED); out.set(x + 4, ground - 11, P.RED)
        }
        1 -> { // pine
            out.rect(x + 6, ground - 5, 2, 5, trunk)
            for (i in 0 until 16) { val half = (i + 2) / 2; out.hline(x + 7 - half, ground - 21 + i, half * 2, if (i % 5 < 2) leafL else leaf) }
        }
        else -> { // bush with flowers
            out.disc(x + 7, ground - 3, 4, leaf); out.disc(x + 11, ground - 2, 3, leafL)
            out.set(x + 6, ground - 5, P.PINK); out.set(x + 10, ground - 4, P.YELLOW)
        }
    }
}

private fun rainCloud(out: Sprite, cx: Int, y: Int, frame: Int) {
    val c = 0xFF6C757DL
    out.disc(cx - 5, y, 3, c); out.disc(cx, y - 1, 4, c); out.disc(cx + 5, y, 3, c); out.hline(cx - 8, y + 3, 17, darken(c))
    for (i in 0 until 4) {
        val dy = Math.floorMod(frame * 2 + i * 5, 14)
        out.vline(cx - 6 + i * 4, y + 5 + dy, 2, P.CYAN)
    }
}

private fun effects(out: Sprite, act: Activity, frame: Int, cx: Int, feetY: Int, curse: Curse?) {
    val headY = feetY - 30
    when (act) {
        Activity.RUN, Activity.JUMP, Activity.LIFT, Activity.PANT, Activity.SQUAT, Activity.PULLUP, Activity.ROW, Activity.CYCLE, Activity.PUNCH -> {
            val d = frame % 6
            if (d < 4) { out.set(cx + 9, headY + 2 + d, P.CYAN); out.set(cx + 9, headY + 3 + d, 0xFFA0E7FFL) }
            if (act == Activity.RUN && frame % 2 == 0) { out.set(cx - 12, feetY - 1, 0xFFE9D8A6L); out.set(cx - 14, feetY - 2, 0xFFE9D8A6L) } // dust
        }
        Activity.CHEER -> {
            for (i in 0 until 6) {
                val x = cx - 18 + Math.floorMod(i * 11 + frame, 36); val y = headY - 6 + Math.floorMod(i * 7 + frame * 2, 26)
                out.set(x, y, listOf(P.YELLOW, P.PINK, P.CYAN, P.LGREEN)[i % 4])
            }
        }
        Activity.DRINK -> if (frame % 12 in 3..9) { out.set(cx + 6, headY + 1 - frame % 3, P.CYAN); out.set(cx + 7, headY - frame % 3, P.CYAN) }
        Activity.YAWN -> if (frame % 16 in 4..11) zzz(out, cx + 10, headY - 4 - frame % 4)
        Activity.EAT -> if (frame % 6 == 0) { out.set(cx + 2, feetY - 1, 0xFFC68642L); out.set(cx - 3, feetY - 1, P.PINK) }
        Activity.WADDLE -> if (frame % 8 < 4) { out.set(cx - 12, headY + 6, P.CYAN); out.set(cx - 12, headY + 7, P.CYAN) }
        else -> Unit
    }
    if (curse == Curse.SUGAR && act == Activity.JUMP) { out.set(cx - 10, headY + (frame % 3), P.YELLOW); out.set(cx + 11, headY + 4 - (frame % 3), P.PINK) }
}

fun zzz(out: Sprite, x: Int, y: Int) {
    out.hline(x, y, 3, P.WHITE); out.set(x + 1, y + 1, P.WHITE); out.hline(x, y + 2, 3, P.WHITE)
}

/** Night-time: in bed under a blanket, moon in the window, Zz rising. */
private fun bedroom(out: Sprite, look: MascotLook, frame: Int, hour: Int) {
    val w = out.w; val h = out.h
    val floorY = h - 10
    out.rect(0, 0, w, floorY, 0xFF3D405BL)
    for (y in 3 until floorY step 6) out.hline(0, y, w, 0xFF35384FL)
    out.rect(0, floorY, w, h - floorY, 0xFF7F5539L)
    for (x in 0 until w step 9) out.vline(x, floorY, h - floorY, 0xFF6B4630L)
    // Window with night sky and moon.
    val wx = 6; val wy = 5; val ww = minOf(26, w / 3); val wh = minOf(18, floorY - 12)
    out.rect(wx - 1, wy - 1, ww + 2, wh + 2, P.DBROWN)
    out.rect(wx, wy, ww, wh, if (hour in 7..18) 0xFF6DD3E8L else 0xFF0B132BL)
    out.disc(wx + ww - 7, wy + 6, 3, 0xFFFFF3B0L)
    out.set(wx + 4, wy + 4, P.WHITE); out.set(wx + 9, wy + 10, P.WHITE)
    out.vline(wx + ww / 2, wy, wh, P.DBROWN); out.hline(wx, wy + wh / 2, ww, P.DBROWN)
    // Bed.
    val bx = w / 2 - 22; val by = floorY - 8
    out.rect(bx, by - 8, 4, 16, P.DBROWN)
    out.rect(bx, by, 46, 6, P.BROWN); out.rect(bx + 2, by + 6, 3, 3, P.DBROWN); out.rect(bx + 41, by + 6, 3, 3, P.DBROWN)
    out.rect(bx + 4, by - 3, 10, 4, P.WHITE) // pillow
    val pose = poseFor(Activity.SLEEP, frame)
    val ch = Characters.get(look, false, pose, frame)
    out.blit(ch, bx + 4, by + 2 - ch.h)
    // Blanket over the body, breathing.
    val rise = if ((frame / 6) % 2 == 0) 0 else 1
    out.rect(bx + 15, by - 6 - rise, 30, 7 + rise, 0xFF4361EEL)
    out.hline(bx + 15, by - 6 - rise, 30, 0xFF7B8CDEL)
    for (x in bx + 18 until bx + 44 step 6) out.set(x, by - 3, 0xFF7B8CDEL)
    val z = (frame / 2) % 12
    zzz(out, bx + 14, by - 12 - z)
    if (z > 5) zzz(out, bx + 20, by - 16 - (z - 5))
}

/** Head-and-shoulders icon of a character (leaderboard rows, shop previews). */
fun portrait(look: MascotLook, bg: Long = 0xFF90E0EFL): Sprite {
    val s = Sprite(24, 22)
    s.fill(bg)
    s.rect(0, 16, 24, 6, darken(bg))
    s.blit(Characters.get(look, false, Pose(eyes = Eyes.OPEN, mouth = Mouth.SMILE)), -4, 2)
    return s
}

/** Duolingo-ish streak flame, flickering; grey when today's streak isn't secured yet. */
fun flameSprite(frame: Int, lit: Boolean): Sprite {
    val s = Sprite(16, 22)
    val outer = if (lit) P.ORANGE else P.DGREY
    val mid = if (lit) P.YELLOW else P.GREY
    val core = if (lit) 0xFFFFF3B0L else P.LGREY
    val f = frame % 4
    // Outer body: a teardrop widening to the bottom, with a flickering tip.
    for (y in 0 until 22) {
        val half = when {
            y < 4 -> y / 2
            y < 16 -> 2 + (y - 4) * 5 / 12
            else -> 7 - (y - 16) / 2
        }
        val sway = if (y < 10) intArrayOf(0, 1, 0, -1)[(f + y / 3) % 4] else 0
        s.hline(8 - half + sway, y, half * 2, outer)
    }
    for (y in 8 until 20) { val half = minOf((y - 8) / 2 + 1, 4) - (if (y > 17) y - 17 else 0); s.hline(8 - half, y, half * 2, mid) }
    for (y in 13 until 19) { val half = if (y < 15) 1 else 2; s.hline(8 - half, y, half * 2, core) }
    if (lit && f % 2 == 0) s.set(3 + f, 2, P.YELLOW)
    return s.outlined()
}
