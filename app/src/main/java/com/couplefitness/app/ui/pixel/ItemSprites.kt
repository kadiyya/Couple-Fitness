package com.couplefitness.app.ui.pixel

import com.couplefitness.app.data.ChestTier
import com.couplefitness.app.domain.Catalog

/**
 * Gym equipment. Floor items are 16px per tile wide and [H] tall (3/4 view: the bottom 16 rows are the
 * floor footprint, the rest rises above it). Extreme items are 16x24 (showcase).
 */
object ItemSprites {
    const val H = 28

    private val cache = HashMap<String, Sprite>()

    fun of(id: String): Sprite = cache.getOrPut(id) { build(id).outlined() }

    private fun build(id: String): Sprite = when (id) {
        // ---- Floor equipment, drawn in 3/4 top-down view: footprint = bottom 16 rows, height rises above ----
        "dumbbell" -> sprite(16, H) {
            rect(1, 15, 14, 3, P.GREY); rect(1, 18, 14, 4, 0xFF33334AL)
            rect(2, 22, 2, 5, P.DGREY); rect(12, 22, 2, 5, P.DGREY)
            for ((i, col) in listOf(P.RED, P.BLUE, P.YELLOW).withIndex()) {
                val x = 2 + i * 4
                rect(x, 13, 1, 4, col); hline(x + 1, 15, 2, P.SILVER); rect(x + 3, 13, 1, 4, col)
            }
        }
        "kettlebell" -> sprite(16, H) {
            disc(5, 21, 3, P.DGREY); set(4, 20, P.GREY); hline(4, 16, 3, P.DGREY); vline(3, 17, 2, P.DGREY); vline(7, 17, 2, P.DGREY)
            disc(11, 23, 3, P.GREEN); set(10, 22, P.LGREEN); hline(10, 18, 3, P.GREEN); vline(9, 19, 2, P.GREEN); vline(13, 19, 2, P.GREEN)
        }
        "yoga_mat" -> sprite(32, H) {
            rect(2, 15, 26, 10, P.PURPLE); hline(2, 17, 26, P.PINK); hline(2, 22, 26, P.PINK); hline(2, 25, 26, darken(P.PURPLE))
            rect(27, 14, 4, 12, darken(P.PURPLE)); vline(28, 15, 10, P.PINK)
        }
        "med_ball" -> sprite(16, H) {
            disc(8, 20, 5, P.RED); hline(3, 20, 11, P.DRED); vline(8, 15, 11, P.DRED); disc(6, 18, 1, 0xFFFF8A8AL)
        }
        "plant" -> sprite(16, H) {
            rect(4, 19, 8, 8, P.BROWN); vline(11, 19, 8, P.DBROWN); rect(3, 17, 10, 2, 0xFFA0522DL); hline(4, 17, 8, P.DBROWN)
            disc(8, 11, 5, P.GREEN); disc(5, 8, 3, P.LGREEN); disc(11, 8, 3, P.GREEN); disc(8, 4, 3, P.LGREEN)
            set(6, 12, P.DGREEN); set(10, 6, P.DGREEN); set(7, 3, P.WHITE)
        }
        "water_cooler" -> sprite(16, H) {
            rect(4, 12, 8, 14, P.WHITE); vline(11, 12, 14, P.LGREY); rect(4, 11, 8, 1, P.LGREY)
            rect(5, 1, 6, 10, P.CYAN); vline(6, 2, 7, 0xFFA0E7FFL); rect(6, 10, 4, 1, P.BLUE)
            set(6, 15, P.BLUE); set(9, 15, P.RED); rect(5, 18, 6, 1, P.GREY); rect(4, 26, 2, 1, P.GREY); rect(10, 26, 2, 1, P.GREY)
        }
        "bench" -> sprite(32, H) {
            rect(3, 4, 2, 20, P.DGREY); rect(27, 4, 2, 20, P.DGREY)
            rect(6, 15, 20, 5, P.RED); hline(6, 15, 20, 0xFFFF6B6BL); rect(6, 20, 20, 2, P.DRED)
            rect(8, 22, 2, 4, P.DGREY); rect(22, 22, 2, 4, P.DGREY)
            hline(0, 7, 32, P.SILVER); rect(0, 4, 2, 7, P.OUT); rect(30, 4, 2, 7, P.OUT)
            rect(1, 24, 6, 2, P.DGREY); rect(25, 24, 6, 2, P.DGREY)
        }
        "treadmill" -> sprite(32, H) {
            rect(1, 17, 25, 8, P.DGREY); rect(2, 18, 23, 6, 0xFF22223AL)
            for (x in 4 until 25 step 4) vline(x, 18, 6, 0xFF34344FL)
            rect(1, 25, 25, 2, 0xFF33334AL)
            vline(25, 6, 14, P.GREY); vline(29, 6, 18, P.GREY); hline(14, 10, 12, P.GREY)
            rect(24, 2, 7, 6, P.DBLUE); rect(25, 3, 5, 3, 0xFF1B4332L); set(26, 4, P.LGREEN); set(28, 4, P.RED)
        }
        "bike" -> sprite(32, H) {
            rect(4, 24, 24, 2, P.DGREY); rect(3, 23, 4, 3, P.DGREY); rect(25, 23, 4, 3, P.DGREY)
            disc(23, 18, 5, P.DGREY); disc(23, 18, 3, P.GREY); disc(23, 18, 1, P.DGREY)
            thick(12, 23, 14, 12, P.RED); thick(13, 17, 21, 15, P.RED); thick(21, 18, 23, 7, P.RED)
            rect(10, 10, 7, 2, P.OUT); rect(21, 6, 6, 2, P.OUT); set(26, 5, P.OUT)
        }
        "punching_bag" -> sprite(16, H) {
            rect(3, 24, 10, 3, P.DGREY)
            rect(4, 4, 8, 20, P.DRED); rect(5, 3, 6, 1, P.DRED); vline(5, 5, 17, P.RED); vline(11, 4, 20, 0xFF6A040FL)
            hline(4, 8, 8, P.OUT); hline(4, 19, 8, P.OUT); rect(6, 1, 4, 2, P.DGREY)
        }
        "pullup_bar" -> sprite(32, H) {
            rect(8, 19, 16, 7, 0xFF3A3D5CL)
            rect(3, 2, 3, 23, P.DGREY); vline(4, 3, 21, P.GREY); rect(26, 2, 3, 23, P.DGREY); vline(27, 3, 21, P.GREY)
            hline(3, 3, 26, P.SILVER); hline(3, 4, 26, P.GREY)
            rect(1, 24, 7, 3, P.DGREY); rect(24, 24, 7, 3, P.DGREY)
        }
        "mirror" -> sprite(32, H) {
            rect(2, 1, 28, 23, P.GOLD); rect(4, 3, 24, 19, 0xFFBDE0FEL); rect(4, 15, 24, 7, 0xFFA2D2FFL)
            line(7, 13, 13, 5, P.WHITE); line(10, 13, 16, 5, P.WHITE); line(20, 18, 24, 14, P.WHITE)
            rect(4, 24, 24, 3, P.DBROWN)
        }
        "speaker" -> sprite(16, H) {
            rect(3, 5, 10, 21, 0xFF22223AL); rect(3, 3, 10, 2, P.DGREY)
            disc(8, 10, 2, P.DGREY); set(8, 10, P.GREY); disc(8, 19, 3, P.DGREY); disc(8, 19, 1, P.GREY); set(11, 6, P.LGREEN)
        }
        "squat_rack" -> sprite(32, H) {
            rect(0, 18, 32, 8, 0xFF9C6644L); for (x in 0 until 32 step 8) vline(x, 18, 8, 0xFF7F5539L); hline(0, 26, 32, 0xFF7F5539L)
            rect(3, 0, 2, 22, P.DGREY); rect(27, 0, 2, 22, P.DGREY); hline(3, 0, 26, P.DGREY)
            rect(5, 9, 2, 2, P.GREY); rect(25, 9, 2, 2, P.GREY)
            hline(0, 8, 32, P.SILVER); rect(0, 5, 2, 7, P.OUT); rect(30, 5, 2, 7, P.OUT); rect(2, 6, 1, 5, P.DGREY); rect(29, 6, 1, 5, P.DGREY)
        }
        "rower" -> sprite(32, H) {
            rect(2, 20, 24, 2, P.DGREY); rect(2, 22, 24, 1, 0xFF33334AL); rect(2, 23, 2, 3, P.DGREY)
            rect(24, 12, 7, 12, P.BLUE); rect(24, 12, 7, 2, P.CYAN); disc(27, 18, 2, P.DBLUE)
            line(24, 12, 21, 6, P.GREY); rect(19, 4, 4, 3, P.OUT); set(20, 5, P.LGREEN)
            rect(8, 17, 5, 3, P.OUT); rect(19, 17, 3, 4, P.DGREY)
        }
        "cable" -> sprite(32, H) {
            rect(0, 24, 32, 3, 0xFF33334AL)
            rect(2, 0, 2, 25, P.DGREY); rect(28, 0, 2, 25, P.DGREY); hline(2, 0, 28, P.DGREY)
            rect(13, 7, 6, 16, P.GREY); for (i in 0..6) hline(13, 8 + i * 2, 6, P.DGREY)
            vline(16, 1, 6, P.SILVER); disc(16, 2, 1, P.GREY); hline(10, 14, 12, P.SILVER)
        }
        "trophy" -> sprite(16, H) {
            rect(3, 16, 10, 11, 0xFF6B4630L); rect(3, 15, 10, 2, P.BROWN); rect(6, 20, 4, 2, P.GOLD)
            rect(5, 3, 6, 6, P.GOLD); vline(6, 4, 4, P.YELLOW); set(4, 4, P.GOLD); set(3, 5, P.GOLD); set(11, 4, P.GOLD); set(12, 5, P.GOLD)
            rect(7, 9, 2, 3, P.GOLD); rect(5, 12, 6, 2, P.DBROWN)
        }
        // ---- Extreme sports gear (16x24, shown in the showcase) ----
        "paraglider" -> sprite(16, 24) {
            for (x in 1..14) { val yy = if (x in 4..11) 2 else 3; rect(x, yy, 1, 3, if (x % 3 == 0) P.YELLOW else P.ORANGE) }
            line(2, 6, 8, 17, P.LGREY); line(13, 6, 8, 17, P.LGREY); line(8, 5, 8, 17, P.LGREY)
            rect(6, 17, 5, 4, P.DBLUE); rect(7, 21, 3, 2, P.OUT)
        }
        "skydive" -> sprite(16, 24) {
            rect(3, 4, 10, 14, P.RED); rect(4, 5, 8, 4, P.DRED); hline(3, 11, 10, P.YELLOW)
            vline(4, 0, 4, P.OUT); vline(11, 0, 4, P.OUT); rect(6, 18, 4, 5, P.OUT); set(10, 14, P.SILVER)
        }
        "snowboard" -> sprite(16, 24) {
            rect(5, 1, 6, 22, P.CYAN); rect(6, 0, 4, 1, P.CYAN); rect(6, 23, 4, 1, P.CYAN)
            line(5, 6, 10, 12, P.PURPLE); line(5, 12, 10, 18, P.PINK)
            rect(6, 8, 4, 2, P.OUT); rect(6, 15, 4, 2, P.OUT)
        }
        "wingsuit" -> sprite(16, 24) {
            rect(6, 1, 4, 4, P.DGREY); rect(7, 2, 2, 1, P.CYAN)
            for (i in 0..6) { hline(7 - i, 5 + i, 2 + 2 * i, P.ORANGE) }
            rect(4, 12, 8, 8, P.ORANGE); line(1, 11, 7, 20, P.OUT); line(14, 11, 8, 20, P.OUT)
            rect(5, 20, 2, 3, P.OUT); rect(9, 20, 2, 3, P.OUT)
        }
        "downhill_bike" -> sprite(16, 24) {
            disc(4, 18, 3, P.OUT); disc(4, 18, 1, P.GREY); disc(12, 18, 3, P.OUT); disc(12, 18, 1, P.GREY)
            line(4, 18, 8, 11, P.LGREEN); line(8, 11, 12, 18, P.LGREEN); line(8, 11, 13, 10, P.LGREEN)
            rect(6, 10, 3, 1, P.OUT); rect(12, 8, 3, 1, P.OUT); vline(12, 9, 9, P.GREY)
        }
        "surfboard" -> sprite(16, 24) {
            rect(5, 2, 6, 20, P.YELLOW); rect(6, 1, 4, 1, P.YELLOW); rect(6, 22, 4, 1, P.YELLOW)
            vline(8, 2, 20, P.RED); rect(6, 18, 4, 2, P.BLUE)
        }
        "ice_axe" -> sprite(16, 24) {
            rect(7, 4, 2, 18, P.DBLUE); rect(7, 18, 2, 4, P.OUT)
            hline(3, 3, 10, P.SILVER); line(3, 3, 1, 6, P.SILVER); rect(11, 2, 3, 3, P.GREY)
            vline(10, 8, 6, P.YELLOW)
        }
        else -> sprite(16, 16) { box(3, 3, 10, 10, P.GREY) }
    }

    fun chest(tier: ChestTier, open: Boolean = false): Sprite {
        val (body, trim) = when (tier) {
            ChestTier.BRONZE -> P.BROWN to 0xFFCD7F32L
            ChestTier.SILVER -> 0xFF5E6472L to P.SILVER
            ChestTier.GOLD -> 0xFF8B5E00L to P.GOLD
        }
        return sprite(16, 16) {
            if (open) {
                rect(2, 2, 12, 3, body); hline(2, 4, 12, trim)
                rect(4, 5, 8, 3, P.YELLOW)
            } else {
                rect(2, 4, 12, 4, body); hline(2, 4, 12, trim); hline(2, 7, 12, trim)
            }
            rect(2, 8, 12, 7, body); vline(2, 8, 7, trim); vline(13, 8, 7, trim); hline(2, 14, 12, trim)
            rect(7, 7, 2, 3, P.YELLOW)
        }.outlined()
    }

    fun allIds() = Catalog.items.map { it.id }
}
