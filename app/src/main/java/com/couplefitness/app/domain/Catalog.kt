package com.couplefitness.app.domain

import com.couplefitness.app.data.Rarity

data class GymItemDef(
    val id: String,
    val name: String,
    val rarity: Rarity,
    /** Width in floor tiles (height is always 1 tile). */
    val width: Int = 1,
) {
    val isExtreme get() = rarity == Rarity.EXTREME
    val shopPrice: Int?
        get() = when (rarity) {
            Rarity.COMMON -> 250
            Rarity.RARE -> 700
            Rarity.EPIC -> 1500
            Rarity.EXTREME -> null // only from chests
        }
}

object Catalog {
    val items = listOf(
        GymItemDef("dumbbell", "Dambıl", Rarity.COMMON),
        GymItemDef("kettlebell", "Kettlebell", Rarity.COMMON),
        GymItemDef("yoga_mat", "Yoga Matı", Rarity.COMMON, 2),
        GymItemDef("med_ball", "Sağlık Topu", Rarity.COMMON),
        GymItemDef("plant", "Saksı Bitkisi", Rarity.COMMON),
        GymItemDef("water_cooler", "Su Sebili", Rarity.COMMON),
        GymItemDef("bench", "Bench Sehpası", Rarity.COMMON, 2),
        GymItemDef("treadmill", "Koşu Bandı", Rarity.RARE, 2),
        GymItemDef("bike", "Kondisyon Bisikleti", Rarity.RARE, 2),
        GymItemDef("punching_bag", "Kum Torbası", Rarity.RARE),
        GymItemDef("pullup_bar", "Barfiks İstasyonu", Rarity.RARE, 2),
        GymItemDef("mirror", "Duvar Aynası", Rarity.RARE, 2),
        GymItemDef("speaker", "Hoparlör", Rarity.RARE),
        GymItemDef("squat_rack", "Squat Kafesi", Rarity.EPIC, 2),
        GymItemDef("rower", "Kürek Makinesi", Rarity.EPIC, 2),
        GymItemDef("cable", "Kablo İstasyonu", Rarity.EPIC, 2),
        GymItemDef("trophy", "Altın Kupa", Rarity.EPIC),
        GymItemDef("paraglider", "Yamaç Paraşütü", Rarity.EXTREME),
        GymItemDef("skydive", "Skydive Paraşütü", Rarity.EXTREME),
        GymItemDef("snowboard", "Snowboard", Rarity.EXTREME),
        GymItemDef("wingsuit", "Wingsuit", Rarity.EXTREME),
        GymItemDef("downhill_bike", "Downhill Bisikleti", Rarity.EXTREME),
        GymItemDef("surfboard", "Sörf Tahtası", Rarity.EXTREME),
        GymItemDef("ice_axe", "Buz Tırmanış Kazması", Rarity.EXTREME),
    )

    private val byId = items.associateBy { it.id }
    fun item(id: String): GymItemDef = byId.getValue(id)
    fun byRarity(r: Rarity) = items.filter { it.rarity == r }

    val wallColors = listOf(
        0xFF3D405BL, 0xFF6D597AL, 0xFF2A6F97L, 0xFF386641L, 0xFFB56576L, 0xFFE09F3EL, 0xFF22223BL,
    )
    val floorColors = listOf(
        0xFF9C6644L, 0xFF6B705CL, 0xFF495057L, 0xFFB08968L, 0xFF283618L, 0xFF7F5539L,
    )
    const val COLOR_PRICE = 300

    /** Floor grid per gym level: columns x rows. */
    fun gridFor(level: Int): Pair<Int, Int> = Pair(8 + 2 * level, 6 + level)

    /** The entrance tile (bottom row, middle): customers walk in here, nothing can be placed on it. */
    fun doorFor(level: Int): Pair<Int, Int> = gridFor(level).let { (c, r) -> Pair(c / 2, r - 1) }
    fun showcaseSlots(level: Int): Int = 3 + 2 * level
    val upgradeCosts = listOf(1500, 3500, 7000)
    val maxLevel get() = upgradeCosts.size
    val levelNames = listOf("Garaj Salonu", "Mahalle Salonu", "Fitness Kulübü", "Mega Arena")
}
