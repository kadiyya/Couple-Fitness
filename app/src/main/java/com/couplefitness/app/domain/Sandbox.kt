package com.couplefitness.app.domain

import com.couplefitness.app.data.AppState
import com.couplefitness.app.data.ChestTier
import com.couplefitness.app.data.Gender
import com.couplefitness.app.data.OwnedItem
import kotlin.random.Random

/** The "sandbox" edition: loads of points and everything unlocked, to try the game out. */
object Sandbox {
    const val POINTS = 9_999_999

    fun unlockAll(s: AppState, rnd: Random = Random(42)): AppState {
        var st = s.copy(points = POINTS, cosmetics = Cosmetics.all.map { it.id }.toSet(), badges = Badges.all.map { it.id }.toSet())
        // Biggest gym, every color.
        val g = st.gym.copy(
            level = Catalog.maxLevel,
            ownedWallColors = Catalog.wallColors.indices.toSet(),
            ownedFloorColors = Catalog.floorColors.indices.toSet(),
        )
        st = st.copy(gym = g)
        // One of every item (extremes go to the showcase).
        var nextId = st.nextId
        val have = st.gym.items.map { it.itemId }.toSet()
        val added = Catalog.items.filter { it.id !in have }.map { OwnedItem(nextId++, it.id) }
        st = st.copy(nextId = nextId, gym = st.gym.copy(items = st.gym.items + added))
        st = autoArrange(st)
        st = st.copy(chests = st.chests + List(5) { ChestTier.BRONZE } + List(5) { ChestTier.SILVER } + List(5) { ChestTier.GOLD })
        if (st.friends.isEmpty()) {
            for ((name, gender) in listOf("Ayşe" to Gender.FEMALE, "Mert" to Gender.MALE, "Deniz" to Gender.FEMALE)) {
                st = Game.addFriend(st, name, gender, rnd)
            }
        }
        return st.copy(sandboxApplied = true)
    }

    /** Tops points back up. */
    fun refill(s: AppState) = s.copy(points = POINTS, chests = s.chests + List(3) { ChestTier.GOLD })

    /**
     * Places every stored floor item in rows with walkways between them (rows 1, 3, 5…, a free tile
     * between items), so customers can reach everything.
     */
    fun autoArrange(s: AppState): AppState {
        var st = s
        val (cols, rows) = Catalog.gridFor(st.gym.level)
        val stored = st.gym.items.filter { it.x == null && !Catalog.item(it.itemId).isExtreme }
            .sortedByDescending { Catalog.item(it.itemId).width }
        for (item in stored) {
            val w = Catalog.item(item.itemId).width
            spot@ for (y in 1 until rows - 1 step 2) {
                var x = 1
                while (x + w <= cols - 1) {
                    val freeAround = Game.itemAt(st.gym, x - 1, y) == null && Game.itemAt(st.gym, x + w, y) == null
                    if (freeAround && Game.canPlace(st.gym, item.uid, x, y)) { st = Game.place(st, item.uid, x, y); break@spot }
                    x++
                }
            }
        }
        return st
    }
}
