package com.couplefitness.app

import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
import com.couplefitness.app.gym.GymSim
import com.couplefitness.app.gym.GymUses
import com.couplefitness.app.gym.NpcState
import com.couplefitness.app.gym.Visitor
import com.couplefitness.app.ui.pixel.Activity
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class GymSimTest {
    private fun profileState(): AppState {
        val t = calcTargets(Gender.MALE, 30, 180, 80.0, ActivityLevel.MODERATE, Goal.MAINTAIN)
        return AppState(profile = Profile("Gürhan", Gender.MALE, 30, 180, 80.0, calorieTarget = t.kcal, proteinTarget = t.protein, carbTarget = t.carbs, fatTarget = t.fat))
    }

    private fun gymWith(vararg placed: Triple<String, Int, Int>, extreme: String? = null, level: Int = 1): Gym {
        val items = placed.mapIndexed { i, (id, x, y) -> OwnedItem(i.toLong() + 1, id, x, y) } +
            listOfNotNull(extreme?.let { OwnedItem(99, it) })
        return Gym(level = level, items = items)
    }

    @Test fun empty_gym_stays_empty() {
        val sim = GymSim(Gym(), seed = 1)
        sim.step(60_000)
        assertEquals(0, sim.capacity)
        assertTrue(sim.npcs.isEmpty())
    }

    @Test fun more_equipment_brings_more_customers_who_use_it() {
        val small = GymSim(gymWith(Triple("treadmill", 1, 1)), seed = 3)
        val big = GymSim(
            gymWith(
                Triple("treadmill", 1, 1), Triple("bike", 4, 1), Triple("bench", 7, 1),
                Triple("dumbbell", 1, 3), Triple("speaker", 3, 3), Triple("rower", 5, 3),
            ), seed = 3,
        )
        assertEquals(1, small.capacity); assertEquals(6, big.capacity)
        var maxSmall = 0; var maxBig = 0
        val seen = mutableSetOf<Activity>()
        repeat(1200) {
            small.step(100); big.step(100)
            maxSmall = maxOf(maxSmall, small.npcs.size); maxBig = maxOf(maxBig, big.npcs.size)
            big.npcs.filter { it.state == NpcState.USING }.forEach { seen += it.activity }
            // Nobody stands inside equipment unless they're using it.
            for (n in big.npcs) if (n.state == NpcState.WALKING && n.onItemUid == null) {
                val tx = n.x.toInt(); val ty = (n.y - 0.25f).toInt()
                if (ty in 0 until big.rows && n.path.isNotEmpty()) assertNull("walks through an item at $tx,$ty", Game.itemAt(big.gym, tx, ty)?.takeIf { (tx to ty) != big.door })
            }
        }
        assertTrue(maxBig > maxSmall)
        assertTrue(maxBig <= big.capacity + 0)
        // Each machine gets its own workout.
        assertTrue(seen.containsAll(listOf(Activity.RUN, Activity.CYCLE, Activity.LIFT, Activity.CURL, Activity.DANCE, Activity.ROW)))
        // One machine, one user at a time.
        repeat(300) {
            big.step(100)
            val using = big.npcs.mapNotNull { it.onItemUid }
            assertEquals(using.size, using.toSet().size)
        }
    }

    @Test fun showcase_draws_watchers() {
        val sim = GymSim(gymWith(Triple("bike", 1, 2), extreme = "wingsuit"), seed = 5)
        var admired = false
        repeat(1500) {
            sim.step(100)
            sim.npcs.filter { it.state == NpcState.ADMIRING && it.activity == Activity.ADMIRE }.forEach { n ->
                admired = true
                assertEquals("stands right under the showcase", 0, (n.y - 0.25f).toInt())
                val (from, to) = GymSim.showcaseColumns(sim.cols, sim.gym.level)
                assertTrue(n.x.toInt() in from..to)
                assertNotNull(n.bubble)
            }
        }
        assertTrue(admired)
    }

    @Test fun falls_are_rare_but_happen() {
        // Many customers over a long time: a few falls, far fewer than workouts.
        val gym = gymWith(
            Triple("treadmill", 1, 1), Triple("bike", 4, 1), Triple("yoga_mat", 7, 1),
            Triple("pullup_bar", 1, 3), Triple("squat_rack", 4, 3), Triple("med_ball", 7, 3),
        )
        val sim = GymSim(gym, seed = 11)
        var workouts = 0
        var lastUsing = emptySet<Int>()
        repeat(36_000) { // one hour
            sim.step(100)
            val using = sim.npcs.filter { it.state == NpcState.USING }.map { it.id }.toSet()
            workouts += (using - lastUsing).size
            lastUsing = using
        }
        assertTrue("falls: ${sim.falls}", sim.falls in 1..workouts / 10)

        // A fall: lying on the floor, dizzy, then they get up and carry on.
        val s2 = GymSim(gym, seed = 2)
        repeat(300) { s2.step(100) }
        assertTrue(s2.forceFall())
        val fallen = s2.npcs.single { it.state == NpcState.FALLEN }
        assertEquals(Activity.FALL, fallen.activity)
        assertNull(fallen.onItemUid)
        s2.step(5000)
        assertTrue(fallen.state != NpcState.FALLEN)
    }

    @Test fun live_visitors_walk_in_stay_and_leave_when_gone() {
        val sim = GymSim(gymWith(Triple("treadmill", 1, 1), extreme = "surfboard"), seed = 4)
        val v = Visitor("u-1", "Ayşe", MascotLook(hair = 2))
        sim.setVisitors(listOf(v))
        sim.step(120_000)
        val n = sim.npcs.single { it.isVisitor }
        assertEquals("Ayşe", n.visitor!!.name)
        assertEquals("visitors don't hog machines", null, n.onItemUid)
        sim.setVisitors(emptyList())
        sim.step(20_000)
        assertTrue(sim.npcs.none { it.isVisitor })
    }

    @Test fun moving_or_storing_items_replans_customers() {
        var g = gymWith(Triple("treadmill", 1, 1), Triple("bike", 4, 1))
        val sim = GymSim(g, seed = 9)
        sim.step(30_000)
        g = g.copy(items = g.items.map { it.copy(x = null, y = null) })
        sim.setGym(g)
        sim.step(30_000)
        assertTrue(sim.npcs.none { it.onItemUid != null })
        assertTrue(sim.npcs.isEmpty())
    }

    @Test fun door_tile_is_kept_free_and_every_item_has_a_use_or_is_decor() {
        var s = Game.buyItem(profileState().copy(points = 5000), "dumbbell").state
        val uid = s.gym.items.single().uid
        val (dx, dy) = Catalog.doorFor(0)
        assertFalse(Game.canPlace(s.gym, uid, dx, dy))
        s = Game.place(s, uid, dx, dy)
        assertNull(s.gym.items.single().x)
        val decor = Catalog.items.filter { !it.isExtreme && GymUses.of(it.id) == null }.map { it.id }
        assertEquals(listOf("plant"), decor)
    }

    @Test fun sandbox_unlocks_everything_and_arranges_the_gym() {
        val s = Sandbox.unlockAll(profileState(), Random(1))
        assertEquals(Sandbox.POINTS, s.points)
        assertTrue(s.sandboxApplied)
        assertEquals(Catalog.maxLevel, s.gym.level)
        assertEquals(Cosmetics.all.map { it.id }.toSet(), s.cosmetics)
        assertEquals(Badges.all.map { it.id }.toSet(), s.badges)
        assertEquals(Catalog.wallColors.indices.toSet(), s.gym.ownedWallColors)
        assertEquals(Catalog.items.map { it.id }.toSet(), s.gym.items.map { it.itemId }.toSet())
        // Every floor item is placed and reachable; extremes fill the showcase.
        val floor = s.gym.items.filter { !Catalog.item(it.itemId).isExtreme }
        assertTrue(floor.all { it.x != null })
        assertEquals(Catalog.byRarity(Rarity.EXTREME).size, Game.showcase(s.gym).size)
        assertEquals(3, s.friends.size)
        assertEquals(15, s.chests.size)
        // Customers can reach all the equipment.
        val sim = GymSim(s.gym, seed = 1)
        val used = mutableSetOf<String>()
        repeat(6000) { sim.step(100); sim.npcs.mapNotNull { it.onItemUid }.forEach { u -> used += s.gym.items.first { it.uid == u }.itemId } }
        assertTrue("used: $used", used.size >= 8)
        // Refill tops up; profile edits don't re-apply.
        assertEquals(Sandbox.POINTS, Sandbox.refill(s.copy(points = 3)).points)
    }

    @Test fun pair_streaks_count_days_both_did_two_tasks() {
        val today = LocalDate.of(2026, 12, 9)
        val now = today.atTime(21, 0)
        var s = profileState()
        val f = Friend(7, "Yağmur", Gender.FEMALE, MascotLook(), remoteUid = "u-y",
            remoteDays = (1L..4L).associate { today.minusDays(it).toString() to setOf(MainTask.WATER, MainTask.SLEEP) } +
                (today.minusDays(6).toString() to setOf(MainTask.WATER, MainTask.SLEEP)))
        s = s.copy(friends = listOf(f))
        for (d in 1L..6L) {
            val date = today.minusDays(d)
            s = Game.toggleMain(s, date, MainTask.FITNESS, date.atTime(10, 0)).state
            s = Game.toggleMain(s, date, MainTask.SUGAR, date.atTime(10, 0)).state
        }
        val ps = pairStreak(s, s.friends.single(), now)
        assertEquals(4, ps.days) // day 5 the friend missed
        assertFalse(ps.meToday); assertFalse(ps.themToday)
        s = Game.toggleMain(s, today, MainTask.FITNESS, now).state
        s = Game.toggleMain(s, today, MainTask.WATER, now).state
        assertTrue(pairStreak(s, s.friends.single(), now).meToday)
        assertEquals(listOf(true, true, true), s.weekFlames(today).take(3)) // Mon 7th .. Wed 9th
        assertEquals(listOf(null, null, null, null), s.weekFlames(today).drop(3))
    }
}
