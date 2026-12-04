package com.couplefitness.app.ui.pixel

import com.couplefitness.app.data.ChestTier
import com.couplefitness.app.domain.Catalog

/** 16px per floor tile; 2-wide items are 32x16. Extreme items are 16x24 (showcase). */
object ItemSprites {
    private val cache = HashMap<String, Sprite>()

    fun of(id: String): Sprite = cache.getOrPut(id) { build(id).outlined() }

    private fun build(id: String): Sprite = when (id) {
        "dumbbell" -> sprite(16, 16) {
            rect(1, 8, 3, 6, P.DGREY); rect(12, 8, 3, 6, P.DGREY)
            rect(4, 10, 8, 2, P.SILVER); vline(2, 9, 4, P.GREY); vline(13, 9, 4, P.GREY)
        }
        "kettlebell" -> sprite(16, 16) {
            rect(5, 4, 6, 1, P.DGREY); vline(4, 5, 3, P.DGREY); vline(11, 5, 3, P.DGREY)
            disc(8, 11, 4, P.DGREY); rect(6, 9, 2, 2, P.GREY); rect(4, 15, 9, 1, P.DGREY)
        }
        "yoga_mat" -> sprite(32, 16) {
            rect(1, 12, 25, 3, P.PURPLE); hline(1, 12, 25, P.PINK)
            disc(28, 12, 3, P.PURPLE); disc(28, 12, 1, P.PINK)
        }
        "med_ball" -> sprite(16, 16) {
            disc(8, 10, 5, P.RED); hline(3, 10, 11, P.DRED); rect(5, 7, 2, 2, 0xFFFF8A8AL)
        }
        "plant" -> sprite(16, 16) {
            rect(5, 11, 6, 5, P.BROWN); hline(4, 11, 8, P.DBROWN)
            disc(8, 7, 3, P.GREEN); disc(5, 5, 2, P.LGREEN); disc(11, 5, 2, P.GREEN); disc(8, 3, 2, P.LGREEN)
        }
        "water_cooler" -> sprite(16, 16) {
            rect(4, 7, 8, 9, P.WHITE); rect(5, 1, 6, 6, P.CYAN); rect(6, 2, 2, 3, 0xFFA0E7FFL)
            set(6, 9, P.BLUE); set(9, 9, P.RED); rect(5, 12, 6, 1, P.GREY)
        }
        "bench" -> sprite(32, 16) {
            rect(3, 8, 26, 3, P.RED); hline(3, 8, 26, 0xFFFF6B6BL)
            rect(5, 11, 2, 5, P.DGREY); rect(25, 11, 2, 5, P.DGREY); rect(4, 15, 24, 1, P.DGREY)
        }
        "treadmill" -> sprite(32, 16) {
            rect(2, 13, 26, 2, P.OUT); rect(3, 12, 24, 1, P.DGREY)
            vline(26, 3, 10, P.GREY); vline(27, 3, 10, P.GREY)
            rect(23, 1, 7, 3, P.DBLUE); set(25, 2, P.LGREEN); set(27, 2, P.RED)
            hline(18, 6, 9, P.GREY)
        }
        "bike" -> sprite(32, 16) {
            disc(9, 12, 3, P.DGREY); disc(9, 12, 1, P.GREY)
            line(9, 12, 18, 6, P.RED); line(18, 6, 22, 13, P.RED); rect(18, 14, 8, 2, P.DGREY)
            rect(15, 5, 5, 1, P.OUT); line(22, 13, 24, 3, P.GREY); rect(23, 2, 4, 1, P.OUT)
        }
        "punching_bag" -> sprite(16, 16) {
            vline(8, 0, 3, P.GREY); rect(4, 3, 8, 12, P.DRED); rect(5, 4, 2, 10, P.RED)
            hline(4, 6, 8, P.OUT); hline(4, 12, 8, P.OUT)
        }
        "pullup_bar" -> sprite(32, 16) {
            rect(4, 1, 2, 15, P.DGREY); rect(26, 1, 2, 15, P.DGREY)
            hline(4, 2, 24, P.SILVER); hline(2, 15, 6, P.DGREY); hline(24, 15, 6, P.DGREY)
        }
        "mirror" -> sprite(32, 16) {
            rect(2, 1, 28, 14, P.GOLD); rect(4, 3, 24, 10, 0xFFBDE0FEL)
            line(7, 11, 12, 4, P.WHITE); line(10, 11, 15, 4, P.WHITE)
        }
        "speaker" -> sprite(16, 16) {
            rect(3, 2, 10, 14, P.OUT); disc(8, 11, 3, P.DGREY); disc(8, 11, 1, P.GREY); disc(8, 5, 1, P.DGREY)
        }
        "squat_rack" -> sprite(32, 16) {
            rect(5, 0, 2, 16, P.DGREY); rect(25, 0, 2, 16, P.DGREY); hline(5, 0, 22, P.DGREY)
            hline(2, 6, 28, P.SILVER); rect(1, 3, 3, 7, P.OUT); rect(28, 3, 3, 7, P.OUT)
            hline(3, 15, 26, P.DGREY)
        }
        "rower" -> sprite(32, 16) {
            hline(2, 13, 28, P.DGREY); rect(2, 14, 2, 2, P.DGREY); rect(27, 14, 2, 2, P.DGREY)
            disc(25, 9, 4, P.BLUE); disc(25, 9, 1, P.CYAN); rect(10, 11, 5, 2, P.OUT); line(20, 6, 16, 9, P.GREY)
        }
        "cable" -> sprite(32, 16) {
            rect(3, 0, 3, 16, P.DGREY); rect(26, 0, 3, 16, P.DGREY); hline(3, 0, 26, P.DGREY)
            rect(13, 4, 6, 9, P.GREY); for (i in 0..3) hline(13, 5 + i * 2, 6, P.DGREY)
            vline(8, 2, 10, P.SILVER); vline(23, 2, 10, P.SILVER); hline(2, 15, 28, P.OUT)
        }
        "trophy" -> sprite(16, 16) {
            rect(4, 1, 8, 6, P.GOLD); rect(5, 2, 2, 3, P.YELLOW)
            set(3, 2, P.GOLD); set(2, 3, P.GOLD); set(12, 2, P.GOLD); set(13, 3, P.GOLD)
            rect(7, 7, 2, 4, P.GOLD); rect(4, 11, 8, 2, P.DBROWN); rect(3, 13, 10, 3, P.BROWN)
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
