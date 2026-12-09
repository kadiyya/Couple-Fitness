package com.couplefitness.app.ui.pixel

import com.couplefitness.app.data.MascotLook

/*
 * Full-body 8-bit character: a chibi figure on a 32x36 canvas, feet on row 35.
 * Poses move the hands/feet; the same figure is the home mascot, the friends' mascots,
 * the gym NPCs and live visitors.
 */

const val CHAR_W = 32
const val CHAR_H = 36

enum class Facing { FRONT, BACK, RIGHT, LEFT }
enum class Eyes { OPEN, CLOSED, HAPPY, WIDE, TIRED, DIZZY }
enum class Mouth { SMILE, GRIN, FLAT, SAD, OPEN, TONGUE, YAWN, CHOCO }
enum class Prop { NONE, DUMBBELL, BOTTLE, DONUT, BARBELL, KETTLEBELL, PULLBAR }

data class Pt(val x: Int, val y: Int)

data class Pose(
    val facing: Facing = Facing.FRONT,
    /** Whole-body vertical offset (negative = up). */
    val bob: Int = 0,
    val lHand: Pt = Pt(9, 25),
    val rHand: Pt = Pt(22, 25),
    val lFoot: Pt = Pt(13, 34),
    val rFoot: Pt = Pt(18, 34),
    /** Hands / feet stay where they are instead of following [bob] (bars, pedals, squats). */
    val handsFixed: Boolean = false,
    val feetFixed: Boolean = false,
    val eyes: Eyes = Eyes.OPEN,
    val mouth: Mouth = Mouth.SMILE,
    val lProp: Prop = Prop.NONE,
    val rProp: Prop = Prop.NONE,
    /** Lying on the ground (sleeping, fallen): the figure is turned on its side. */
    val lying: Boolean = false,
    val blush: Boolean = false,
    val brows: Boolean = false,
    /** Belly wobble frame for the "fat" body. */
    val jiggle: Boolean = false,
)

data class CharKey(val look: MascotLook, val fat: Boolean, val pose: Pose, val frame: Int)

private val SHORTS = 0xFF2B2D42L
private val SHOE = 0xFFF2E9E4L
private val SOLE = 0xFFE63946L

object Characters {
    private val cache = object : LinkedHashMap<CharKey, Sprite>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CharKey, Sprite>?) = size > 800
    }

    /** Outlined character sprite; lying poses come back as a 36x32 sprite resting on the bottom row. */
    @Synchronized
    fun get(look: MascotLook, fat: Boolean, pose: Pose, frame: Int = 0): Sprite {
        // Only the hat/glasses use the frame (sparkle / pom-pom); keep the cache small otherwise.
        val f = if (look.hat == 3 || look.hat == 5 || look.glasses == 1) frame % 8 else 0
        val key = CharKey(look, fat, pose, f)
        return cache.getOrPut(key) { build(look, fat, pose, f) }
    }

    private fun build(look: MascotLook, fat: Boolean, pose: Pose, frame: Int): Sprite {
        val s = Sprite(CHAR_W, CHAR_H)
        when (pose.facing) {
            Facing.FRONT -> drawFront(s, look, fat, pose, frame, back = false)
            Facing.BACK -> drawFront(s, look, fat, pose, frame, back = true)
            Facing.RIGHT -> drawSide(s, look, fat, pose, frame)
            Facing.LEFT -> drawSide(s, look, fat, pose.copy(lHand = mirror(pose.lHand), rHand = mirror(pose.rHand), lFoot = mirror(pose.lFoot), rFoot = mirror(pose.rFoot)), frame)
        }
        var out = if (pose.facing == Facing.LEFT) s.flipH().outlined() else s.outlined()
        if (pose.lying) {
            // Head to the left, resting on the ground line.
            val r = out.rotateCCW()
            val drop = r.h - 1 - r.bottomRow()
            out = Sprite(r.w, r.h).also { it.blit(r, 0, drop) }
        }
        return out
    }

    private fun mirror(p: Pt) = Pt(CHAR_W - 1 - p.x, p.y)
}

fun Sprite.rotateCCW(): Sprite {
    val o = Sprite(h, w)
    for (y in 0 until h) for (x in 0 until w) o.set(y, w - 1 - x, px[y * w + x])
    return o
}

private class Colors(look: MascotLook) {
    val skin = MascotPalette.skins[look.skin.mod(MascotPalette.skins.size)]
    val hair = MascotPalette.hairs[look.hair.mod(MascotPalette.hairs.size)]
    val shirt = MascotPalette.shirts[look.shirt.mod(MascotPalette.shirts.size)]
    val skinD = darken(skin)
    val shirtD = darken(shirt)
    val shirtL = lighten(shirt)
}

private fun drawFront(s: Sprite, look: MascotLook, fat: Boolean, p: Pose, frame: Int, back: Boolean) {
    val c = Colors(look)
    val b = p.bob
    fun hp(pt: Pt) = if (p.handsFixed) pt else Pt(pt.x, pt.y + b)
    fun fp(pt: Pt) = if (p.feetFixed) pt else Pt(pt.x, pt.y + b)
    val wide = if (fat) 2 else 0
    var lh = hp(p.lHand); var rh = hp(p.rHand)
    var lf = fp(p.lFoot); var rf = fp(p.rFoot)
    if (fat) { lh = Pt(lh.x - 2, lh.y); rh = Pt(rh.x + 2, rh.y); lf = Pt(lf.x - 1, lf.y); rf = Pt(rf.x + 1, rf.y) }
    if (back) { val t = lh; lh = rh; rh = t; val u = lf; lf = rf; rf = u }

    // Legs (behind the shorts), then shoes.
    val lHip = Pt(13 - wide / 2, 27 + b); val rHip = Pt(17 + wide / 2, 27 + b)
    s.thick(lHip.x, lHip.y, lf.x, lf.y - 1, c.skin); s.thick(rHip.x, rHip.y, rf.x, rf.y - 1, c.skin)
    shoe(s, lf, 0); shoe(s, rf, 0)

    // Torso + shorts.
    val tx = 11 - wide; val tw = 10 + wide * 2
    s.rect(tx, 25 + b, tw, 3, SHORTS)
    s.rect(tx, 17 + b, tw, 8, c.shirt)
    s.vline(tx, 17 + b, 8, c.shirtD); s.hline(tx, 24 + b, tw, c.shirtD)
    if (!back) {
        s.rect(15, 17 + b, 2, 1, c.skin) // collar
        s.hline(tx + 1, 18 + b, 2, c.shirtL)
    }
    if (fat) {
        val r = if (p.jiggle) 5 else 4
        s.disc(16, 23 + b, r, c.shirt); if (!back) { s.disc(16, 23 + b, r - 1, c.shirtL); s.set(16, 23 + b, c.shirtD) }
        s.rect(tx - 1, 20 + b, tw + 2, 5, c.shirt)
    }

    // Arms: sleeve at the shoulder, skin to the hand.
    val lSh = Pt(tx, 18 + b); val rSh = Pt(tx + tw - 2, 18 + b)
    // Arms raised above the head are drawn after it, so they read as raised (not hidden behind the head).
    val lUp = lh.y < 10 + b; val rUp = rh.y < 10 + b
    if (!lUp) arm(s, lSh, lh, c)
    if (!rUp) arm(s, rSh, rh, c)

    // Head 12x11 with rounded corners.
    val hx = 10 - wide / 2; val hw = 12 + wide; val hy = 6 + b
    s.rect(hx, hy, hw, 11, c.skin)
    s.set(hx, hy, 0); s.set(hx + hw - 1, hy, 0); s.set(hx, hy + 10, 0); s.set(hx + hw - 1, hy + 10, 0)
    s.hline(hx + 1, hy + 10, hw - 2, c.skinD)
    if (fat) { s.set(hx - 1, hy + 6, c.skin); s.set(hx + hw, hy + 6, c.skin); s.set(hx - 1, hy + 7, c.skin); s.set(hx + hw, hy + 7, c.skin) }
    s.set(hx - 1, hy + 5, c.skin); s.set(hx + hw, hy + 5, c.skin) // ears

    if (back) {
        hairBack(s, look.hairStyle, c.hair, c.skin, hx, hy, hw)
    } else {
        hairFront(s, look.hairStyle, c.hair, c.skin, hx, hy, hw)
        face(s, p, 16, hy, frame)
    }
    drawHat(s, look.hat, hx, hw, hy, frame)
    if (!back) drawGlasses(s, look.glasses, hy + 5, frame, dx = 4)
    if (lUp) arm(s, lSh, lh, c)
    if (rUp) arm(s, rSh, rh, c)
    if (p.lProp == Prop.PULLBAR) { s.hline(2, lh.y + 1, 28, P.SILVER); s.hline(2, lh.y + 2, 28, P.GREY) ; s.rect(lh.x, lh.y, 2, 2, c.skin); s.rect(rh.x, rh.y, 2, 2, c.skin) }

    // Props in hands (drawn last so they're in front).
    prop(s, p.lProp, lh, left = true); prop(s, p.rProp, rh, left = false)
    if (p.lProp == Prop.BARBELL && p.rProp == Prop.BARBELL) barbell(s, lh, rh)
}

private fun drawSide(s: Sprite, look: MascotLook, fat: Boolean, p: Pose, frame: Int) {
    val c = Colors(look)
    val b = p.bob
    fun hp(pt: Pt) = if (p.handsFixed) pt else Pt(pt.x, pt.y + b)
    fun fp(pt: Pt) = if (p.feetFixed) pt else Pt(pt.x, pt.y + b)
    val lh = hp(p.lHand); val rh = hp(p.rHand); val lf = fp(p.lFoot); val rf = fp(p.rFoot)
    val wide = if (fat) 2 else 0
    val hip = Pt(15, 27 + b)
    val sh = Pt(15, 18 + b)

    // Far limbs (left) a shade darker, behind the body.
    s.thick(hip.x, hip.y, lf.x, lf.y - 1, c.skinD); shoe(s, lf, 1, dark = true)
    arm(s, sh, lh, c, dark = true)

    // Torso.
    val tx = 13 - wide; val tw = 6 + wide * 2
    s.rect(tx, 25 + b, tw, 3, SHORTS)
    s.rect(tx, 17 + b, tw, 8, c.shirt); s.vline(tx, 17 + b, 8, c.shirtD); s.hline(tx, 24 + b, tw, c.shirtD)
    if (fat) { val r = if (p.jiggle) 5 else 4; s.disc(tx + tw - 1, 22 + b, r, c.shirt); s.disc(tx + tw - 1, 22 + b, r - 2, c.shirtL) }

    // Near leg + arm.
    s.thick(hip.x + 1, hip.y, rf.x, rf.y - 1, c.skin); shoe(s, rf, 1)

    // Head.
    val hx = 10; val hw = 12; val hy = 6 + b
    s.rect(hx, hy, hw, 11, c.skin)
    s.set(hx, hy, 0); s.set(hx + hw - 1, hy, 0); s.set(hx, hy + 10, 0); s.set(hx + hw - 1, hy + 10, 0)
    s.hline(hx + 1, hy + 10, hw - 2, c.skinD)
    s.set(hx + hw, hy + 6, c.skin) // nose
    if (fat) { s.rect(hx + hw - 2, hy + 7, 2, 2, c.skin); s.set(hx + hw, hy + 8, c.skin) }
    hairSide(s, look.hairStyle, c.hair, c.skin, hx, hy, hw)
    s.set(hx + 4, hy + 5, c.skinD); s.set(hx + 4, hy + 6, c.skinD) // ear
    sideFace(s, p, hx, hy, frame)
    drawHat(s, look.hat, hx, hw, hy, frame)
    when (look.glasses) {
        1, 3 -> { s.rect(hx + 7, hy + 5, 4, 2, P.BLACK); s.hline(hx + 4, hy + 5, 3, P.BLACK); s.set(hx + 8, hy + 5, P.WHITE) }
        2 -> { s.hline(hx + 7, hy + 4, 4, P.BROWN); s.hline(hx + 7, hy + 7, 4, P.BROWN); s.vline(hx + 10, hy + 5, 2, P.BROWN); s.hline(hx + 4, hy + 5, 3, P.BROWN) }
    }
    arm(s, sh, rh, c)
    prop(s, p.lProp, lh, left = true); prop(s, p.rProp, rh, left = false)
    if (p.lProp == Prop.BARBELL && p.rProp == Prop.BARBELL) barbell(s, lh, rh)
}

private fun arm(s: Sprite, from: Pt, to: Pt, c: Colors, dark: Boolean = false) {
    val skin = if (dark) c.skinD else c.skin
    val sleeve = if (dark) c.shirtD else c.shirt
    val mx = from.x + (to.x - from.x) / 3; val my = from.y + (to.y - from.y) / 3
    s.thick(from.x, from.y, to.x, to.y, skin)
    s.thick(from.x, from.y, mx, my, sleeve)
    s.rect(to.x, to.y, 2, 2, skin)
}

private fun shoe(s: Sprite, f: Pt, dir: Int, dark: Boolean = false) {
    val top = if (dark) darken(SHOE) else SHOE
    if (dir == 0) { s.rect(f.x - 1, f.y - 1, 4, 1, top); s.rect(f.x - 1, f.y, 4, 1, SOLE) }
    else { s.rect(f.x - 1, f.y - 1, 5, 1, top); s.rect(f.x - 1, f.y, 5, 1, SOLE) }
}

private fun prop(s: Sprite, p: Prop, h: Pt, left: Boolean) {
    when (p) {
        Prop.DUMBBELL -> {
            s.hline(h.x - 2, h.y + 1, 6, P.SILVER)
            s.rect(h.x - 3, h.y - 1, 2, 4, P.DGREY); s.rect(h.x + 3, h.y - 1, 2, 4, P.DGREY)
        }
        Prop.KETTLEBELL -> { s.disc(h.x + 1, h.y + 4, 2, P.DGREY); s.set(h.x + 1, h.y + 3, P.GREY); s.hline(h.x, h.y + 1, 2, P.DGREY) }
        Prop.BOTTLE -> {
            s.rect(h.x, h.y - 4, 2, 6, P.CYAN); s.set(h.x, h.y - 3, 0xFFA0E7FFL)
            s.rect(h.x, h.y - 5, 2, 1, P.WHITE)
        }
        Prop.DONUT -> {
            val x = if (left) h.x - 2 else h.x + 1
            s.disc(x, h.y - 1, 2, P.PINK); s.set(x, h.y - 1, 0xFFC68642L); s.set(x - 1, h.y - 2, P.YELLOW); s.set(x + 1, h.y, P.CYAN)
        }
        Prop.BARBELL, Prop.PULLBAR, Prop.NONE -> Unit
    }
}

private fun barbell(s: Sprite, l: Pt, r: Pt) {
    val y = (l.y + r.y) / 2
    s.hline(l.x - 6, y, r.x - l.x + 14, P.SILVER)
    s.rect(l.x - 6, y - 3, 2, 7, P.DGREY); s.rect(l.x - 4, y - 2, 1, 5, P.GREY)
    s.rect(r.x + 6, y - 3, 2, 7, P.DGREY); s.rect(r.x + 5, y - 2, 1, 5, P.GREY)
}

private fun face(s: Sprite, p: Pose, cx: Int, hy: Int, frame: Int) {
    val ey = hy + 5
    val lx = cx - 4; val rx = cx + 2
    when (p.eyes) {
        Eyes.OPEN -> for (x in listOf(lx, rx)) { s.rect(x, ey, 2, 2, P.OUT); s.set(x, ey, P.WHITE) }
        Eyes.CLOSED -> { s.hline(lx, ey + 1, 2, P.OUT); s.hline(rx, ey + 1, 2, P.OUT) }
        Eyes.HAPPY -> for (x in listOf(lx, rx)) { s.set(x - 1, ey + 1, P.OUT); s.hline(x, ey, 2, P.OUT); s.set(x + 2, ey + 1, P.OUT) }
        Eyes.WIDE -> for (x in listOf(lx, rx)) { s.rect(x, ey - 1, 2, 3, P.WHITE); s.set(x + frame % 2, ey + 1, P.OUT) }
        Eyes.TIRED -> for (x in listOf(lx, rx)) { s.hline(x, ey + 1, 2, P.OUT); s.hline(x, ey + 2, 2, 0xFF8E7DBEL) }
        Eyes.DIZZY -> for (x in listOf(lx, rx)) { s.set(x - 1, ey - 1, P.OUT); s.set(x, ey, P.OUT); s.set(x + 1, ey + 1, P.OUT); s.set(x + 1, ey - 1, P.OUT); s.set(x - 1, ey + 1, P.OUT) }
    }
    if (p.brows) { s.set(lx, ey - 2, P.OUT); s.set(lx + 1, ey - 1, P.OUT); s.set(rx + 1, ey - 2, P.OUT); s.set(rx, ey - 1, P.OUT) }
    if (p.blush) { s.set(lx - 1, ey + 2, 0xFFFF8FA3L); s.set(rx + 2, ey + 2, 0xFFFF8FA3L) }
    val my = hy + 8
    val mx = cx - 2
    when (p.mouth) {
        Mouth.SMILE -> { s.set(mx, my, P.DRED); s.hline(mx + 1, my + 1, 2, P.DRED); s.set(mx + 3, my, P.DRED) }
        Mouth.GRIN -> { s.rect(mx, my, 4, 2, P.DRED); s.hline(mx, my, 4, P.WHITE) }
        Mouth.FLAT -> s.hline(mx + 1, my, 2, P.DRED)
        Mouth.SAD -> { s.set(mx, my + 1, P.DRED); s.hline(mx + 1, my, 2, P.DRED); s.set(mx + 3, my + 1, P.DRED) }
        Mouth.OPEN -> s.rect(mx + 1, my, 2, 2, P.DRED)
        Mouth.TONGUE -> { s.hline(mx, my, 4, 0xFFB5838DL); s.rect(mx + 1, my + 1, 2, 1 + frame % 2, P.PINK) }
        Mouth.YAWN -> { s.rect(mx, my - 1, 4, 3, P.DRED); s.hline(mx + 1, my + 1, 2, P.PINK) }
        Mouth.CHOCO -> { s.hline(mx, my, 4, P.DRED); s.set(mx + 3, my + 1, 0xFF6F4E37L); s.set(mx - 1, my - 1, 0xFF6F4E37L) }
    }
}

private fun sideFace(s: Sprite, p: Pose, hx: Int, hy: Int, frame: Int) {
    val ex = hx + 8; val ey = hy + 5
    when (p.eyes) {
        Eyes.OPEN -> { s.rect(ex, ey, 2, 2, P.OUT); s.set(ex + 1, ey, P.WHITE) }
        Eyes.CLOSED, Eyes.TIRED -> s.hline(ex, ey + 1, 2, P.OUT)
        Eyes.HAPPY -> { s.set(ex - 1, ey + 1, P.OUT); s.hline(ex, ey, 2, P.OUT); s.set(ex + 2, ey + 1, P.OUT) }
        Eyes.WIDE -> { s.rect(ex, ey - 1, 2, 3, P.WHITE); s.set(ex + 1, ey + frame % 2, P.OUT) }
        Eyes.DIZZY -> { s.set(ex, ey, P.OUT); s.set(ex + 1, ey + 1, P.OUT); s.set(ex + 1, ey - 1, P.OUT) }
    }
    if (p.blush) s.set(ex - 1, ey + 2, 0xFFFF8FA3L)
    val my = hy + 8; val mx = hx + 9
    when (p.mouth) {
        Mouth.SMILE, Mouth.CHOCO -> { s.set(mx, my, P.DRED); s.set(mx + 1, my - 1, P.DRED) }
        Mouth.GRIN -> { s.rect(mx, my - 1, 2, 2, P.DRED); s.set(mx + 1, my - 1, P.WHITE) }
        Mouth.FLAT -> s.hline(mx, my, 2, P.DRED)
        Mouth.SAD -> { s.set(mx, my - 1, P.DRED); s.set(mx + 1, my, P.DRED) }
        Mouth.OPEN, Mouth.YAWN -> s.rect(mx, my - 1, 2, 2, P.DRED)
        Mouth.TONGUE -> { s.hline(mx, my - 1, 2, P.DRED); s.rect(mx + 1, my, 2, 1, P.PINK) }
    }
}

private fun hairFront(s: Sprite, style: Int, hair: Long, skin: Long, hx: Int, hy: Int, hw: Int) {
    when (style.mod(5)) {
        0 -> { s.rect(hx, hy - 1, hw, 3, hair); s.rect(hx + 1, hy - 2, hw - 2, 1, hair); s.set(hx, hy + 2, hair); s.set(hx + hw - 1, hy + 2, hair); s.set(hx + 3, hy + 2, hair) }
        1 -> {
            s.rect(hx, hy - 1, hw, 3, hair); s.rect(hx + 1, hy - 2, hw - 2, 1, hair)
            s.rect(hx - 1, hy, 2, 13, hair); s.rect(hx + hw - 1, hy, 2, 13, hair)
            s.rect(hx + hw / 2 - 1, hy + 2, 3, 1, hair)
        }
        2 -> {
            s.rect(hx, hy - 1, hw, 3, hair)
            var x = hx; while (x < hx + hw) { s.set(x, hy - 2, hair); s.set(x + 1, hy - 3, hair); s.set(x + 1, hy - 2, hair); x += 3 }
        }
        3 -> { s.rect(hx, hy - 1, hw, 3, hair); s.rect(hx + 1, hy - 2, hw - 2, 1, hair); s.disc(hx + hw / 2, hy - 4, 2, hair); s.set(hx + hw / 2 + 1, hy - 5, lighten(hair)) }
        4 -> { s.set(hx + 3, hy + 1, lighten(skin)); s.set(hx + 4, hy + 1, lighten(skin)); s.set(hx + 4, hy + 2, lighten(skin)) }
    }
}

private fun hairBack(s: Sprite, style: Int, hair: Long, skin: Long, hx: Int, hy: Int, hw: Int) {
    when (style.mod(5)) {
        4 -> { s.set(hx + 4, hy + 2, lighten(skin)); s.set(hx + 5, hy + 2, lighten(skin)) }
        else -> {
            s.rect(hx, hy - 1, hw, 9, hair); s.rect(hx + 1, hy - 2, hw - 2, 1, hair)
            s.hline(hx + 2, hy + 1, 3, lighten(hair))
            when (style.mod(5)) {
                1 -> s.rect(hx - 1, hy, hw + 2, 14, hair)
                2 -> { var x = hx; while (x < hx + hw) { s.set(x + 1, hy - 3, hair); x += 3 } }
                3 -> s.disc(hx + hw / 2, hy - 3, 2, hair)
            }
        }
    }
}

private fun hairSide(s: Sprite, style: Int, hair: Long, skin: Long, hx: Int, hy: Int, hw: Int) {
    when (style.mod(5)) {
        0 -> { s.rect(hx, hy - 1, hw - 1, 3, hair); s.rect(hx, hy, 4, 5, hair); s.rect(hx + 1, hy - 2, hw - 3, 1, hair) }
        1 -> { s.rect(hx, hy - 1, hw - 1, 3, hair); s.rect(hx - 1, hy, 5, 13, hair); s.rect(hx + 1, hy - 2, hw - 3, 1, hair) }
        2 -> { s.rect(hx, hy - 1, hw - 1, 3, hair); s.rect(hx, hy, 3, 4, hair); var x = hx; while (x < hx + hw - 2) { s.set(x, hy - 2, hair); s.set(x - 1, hy - 3, hair); x += 3 } }
        3 -> { s.rect(hx, hy - 1, hw - 1, 3, hair); s.rect(hx, hy, 4, 5, hair); s.disc(hx + 2, hy - 2, 2, hair) }
        4 -> { s.set(hx + 5, hy + 1, lighten(skin)); s.set(hx + 6, hy + 1, lighten(skin)) }
    }
}
