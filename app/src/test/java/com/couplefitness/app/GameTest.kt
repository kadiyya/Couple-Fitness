package com.couplefitness.app

import com.couplefitness.app.ai.AiReply
import com.couplefitness.app.ai.MealPrompt
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
import com.couplefitness.app.ui.pixel.ItemSprites
import com.couplefitness.app.ui.pixel.*
import com.couplefitness.app.notify.Reminders
import com.couplefitness.app.sync.UserDoc
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

class GameTest {
    private val day1 = LocalDate.of(2026, 12, 1)
    private fun at(d: LocalDate, h: Int = 10) = d.atTime(h, 0)

    private fun base(): AppState {
        val t = calcTargets(Gender.MALE, 30, 180, 80.0, ActivityLevel.MODERATE, Goal.MAINTAIN)
        return AppState(profile = Profile("Gürhan", Gender.MALE, 30, 180, 80.0, calorieTarget = t.kcal, proteinTarget = t.protein, carbTarget = t.carbs, fatTarget = t.fat))
    }

    @Test fun targets_are_reasonable() {
        val m = calcTargets(Gender.MALE, 30, 180, 80.0, ActivityLevel.MODERATE, Goal.MAINTAIN)
        assertTrue(m.kcal in 2600..2900)
        val f = calcTargets(Gender.FEMALE, 28, 165, 60.0, ActivityLevel.LIGHT, Goal.LOSE)
        assertTrue(f.kcal in 1350..1650)
        assertTrue(f.protein >= 100)
        assertEquals(2.5, waterLitres(Gender.MALE), 0.0)
        assertEquals(2.0, waterLitres(Gender.FEMALE), 0.0)
        assertTrue(mainTaskTitle(MainTask.WATER, Gender.MALE).contains("2,5"))
        assertTrue(mainTaskTitle(MainTask.WATER, Gender.FEMALE).contains(" 2 litre"))
    }

    @Test fun ticking_main_tasks_gives_and_takes_100() {
        var s = base()
        s = Game.toggleMain(s, day1, MainTask.FITNESS, at(day1)).state
        s = Game.toggleMain(s, day1, MainTask.WATER, at(day1)).state
        s = Game.toggleMain(s, day1, MainTask.SLEEP, at(day1)).state
        assertEquals(300, s.points)
        s = Game.toggleMain(s, day1, MainTask.SLEEP, at(day1)).state
        assertEquals(200, s.points)
        assertEquals(setOf(MainTask.FITNESS, MainTask.WATER), s.day(day1).mainDone)
    }

    @Test fun three_qualifying_days_give_one_chest() {
        var s = base()
        for (i in 0..2) {
            val d = day1.plusDays(i.toLong())
            s = Game.toggleMain(s, d, MainTask.FITNESS, at(d)).state
            val o = Game.toggleMain(s, d, MainTask.WATER, at(d))
            s = o.state
            if (i < 2) assertTrue(s.chests.isEmpty()) else assertTrue(o.events.any { it.contains("Sandık") })
        }
        assertEquals(listOf(ChestTier.BRONZE), s.chests)
        assertEquals(3, s.personalStreak(day1.plusDays(2)))
        // Re-ticking on the same day doesn't pay twice.
        val d3 = day1.plusDays(2)
        s = Game.toggleMain(s, d3, MainTask.WATER, at(d3)).state
        s = Game.toggleMain(s, d3, MainTask.WATER, at(d3)).state
        assertEquals(1, s.chests.size)
    }

    @Test fun streak_breaks_on_a_missed_day() {
        var s = base()
        for (i in listOf(0, 1, 3)) {
            val d = day1.plusDays(i.toLong())
            s = Game.toggleMain(s, d, MainTask.FITNESS, at(d)).state
            s = Game.toggleMain(s, d, MainTask.SUGAR, at(d)).state
        }
        assertEquals(1, s.personalStreak(day1.plusDays(3)))
        assertTrue(s.chests.isEmpty())
    }

    @Test fun better_chest_with_long_group_streak() {
        assertEquals(ChestTier.BRONZE, chestTierFor(0))
        assertEquals(ChestTier.SILVER, chestTierFor(3))
        assertEquals(ChestTier.GOLD, chestTierFor(9))
    }

    @Test fun side_quest_weekly_completion() {
        var s = Game.addSideQuest(base(), "Yoga yap", 3)
        val id = s.sideQuests.single().id
        val mon = LocalDate.of(2026, 11, 30) // Monday
        s = Game.toggleSide(s, mon, id).state
        s = Game.toggleSide(s, mon.plusDays(2), id).state
        assertEquals(20, s.points)
        val o = Game.toggleSide(s, mon.plusDays(4), id)
        assertEquals(20 + 10 + 50, o.state.points)
        assertEquals(3, o.state.sideCountThisWeek(id, mon))
        // Next week starts from zero.
        assertEquals(0, o.state.sideCountThisWeek(id, mon.plusDays(7)))
        // Unticking takes the completion bonus back.
        assertEquals(20, Game.toggleSide(o.state, mon.plusDays(4), id).state.points)
    }

    @Test fun nickname_only_after_deadline_and_below_two_tasks() {
        val d = day1
        assertNull(curseFor(emptySet(), d, at(d, 19), 20))
        val c = curseFor(setOf(MainTask.WATER), d, at(d, 21), 20)
        assertNotNull(c)
        assertNotEquals(MainTask.WATER, c!!.task)
        assertNull(curseFor(setOf(MainTask.WATER, MainTask.SLEEP), d, at(d, 23), 20))
        assertEquals("Obez Gürhan", displayName("Gürhan", Curse.FAT))
        // The nickname stays the same all evening.
        assertEquals(c, curseFor(setOf(MainTask.WATER), d, at(d, 23), 20))
        // A past day that failed also counts.
        assertNotNull(curseFor(emptySet(), d, at(d.plusDays(1), 8), 20))
    }

    @Test fun nutrition_bonus_paid_once_for_past_days() {
        var s = base()
        val p = s.profile!!
        s = Game.addMeal(s, day1, Meal(0, "Gün", p.calorieTarget, p.proteinTarget, p.carbTarget, p.fatTarget))
        assertEquals(0, Game.settlePastDays(s, day1).state.points) // same day: not yet
        val o = Game.settlePastDays(s, day1.plusDays(1))
        assertEquals(20, o.state.points)
        assertEquals(20, Game.settlePastDays(o.state, day1.plusDays(2)).state.points)
        // Way over target → no bonus
        var s2 = Game.addMeal(base(), day1, Meal(0, "Ziyafet", p.calorieTarget * 2, 300, 400, 150))
        assertEquals(0, Game.settlePastDays(s2, day1.plusDays(1)).state.points)
    }

    @Test fun chest_drops_and_extreme_items_go_to_showcase() {
        var s = base().copy(chests = List(200) { ChestTier.GOLD })
        val rnd = Random(42)
        val drops = mutableListOf<GymItemDef>()
        repeat(200) { val r = Game.openChest(s, ChestTier.GOLD, rnd)!!; s = r.first; drops += r.second }
        assertTrue(s.chests.isEmpty())
        val extreme = drops.count { it.isExtreme }
        assertTrue("extreme=$extreme", extreme in 10..60)
        assertEquals(200, s.gym.items.size)
        assertTrue(Game.showcase(s.gym).all { Catalog.item(it.itemId).isExtreme })
    }

    @Test fun placing_items_respects_bounds_and_overlap() {
        var s = Game.buyItem(base().copy(points = 5000), "bench").state
        s = Game.buyItem(s, "dumbbell").state
        val bench = s.gym.items[0].uid; val db = s.gym.items[1].uid
        val (cols, _) = Catalog.gridFor(0)
        assertFalse(Game.canPlace(s.gym, bench, cols - 1, 0)) // 2 wide, would stick out
        s = Game.place(s, bench, 0, 0)
        assertFalse(Game.canPlace(s.gym, db, 1, 0)) // overlaps bench
        s = Game.place(s, db, 2, 0)
        assertEquals(db, Game.itemAt(s.gym, 2, 0)!!.uid)
        assertEquals(bench, Game.itemAt(s.gym, 1, 0)!!.uid)
        s = Game.store(s, bench)
        assertNull(Game.itemAt(s.gym, 0, 0))
        assertEquals(5000 - 500, s.points)
    }

    @Test fun shop_and_upgrades_cost_points() {
        var s = base().copy(points = 2000)
        assertEquals("Yeterli puan yok", Game.buyChest(s.copy(points = 10), ChestTier.BRONZE).events.single())
        s = Game.upgradeGym(s).state
        assertEquals(1, s.gym.level)
        assertEquals(500, s.points)
        s = Game.buyOrApplyWall(s, 3).state
        assertEquals(3, s.gym.wallColor); assertEquals(200, s.points)
        s = Game.buyOrApplyWall(s, 0).state // owned → free
        assertEquals(200, s.points)
        assertNull(Catalog.item("wingsuit").shopPrice)
    }

    @Test fun friend_sim_is_deterministic_and_reveals_over_the_day() {
        val s = Game.addFriend(base(), "Yağmur", Gender.FEMALE, Random(1))
        val f = s.friends.single()
        val morning = FriendSim.mainDone(f, day1, at(day1, 6))
        val night = FriendSim.mainDone(f, day1, at(day1, 23))
        assertTrue(morning.isEmpty())
        assertTrue(night.containsAll(morning))
        assertEquals(night, FriendSim.mainDone(f, day1, at(day1, 23)))
    }

    @Test fun parses_ai_json_replies() {
        val q = MealPrompt.parse("""{"type":"question","text":"Kaç yumurta?"}""")
        assertEquals(AiReply.Question("Kaç yumurta?"), q)
        val r = MealPrompt.parse("```json\n{\"type\":\"result\",\"items\":[{\"name\":\"Yumurta\",\"amount\":\"2 adet\",\"kcal\":155,\"protein\":13,\"carbs\":1.2,\"fat\":11}],\"note\":\"haşlanmış\"}\n```") as AiReply.Result
        assertEquals(155, r.kcal); assertEquals(1, r.carbs); assertEquals("haşlanmış", r.note)
        assertTrue(MealPrompt.parse("düz metin") is AiReply.Question)
    }

    @Test fun sprites_render_for_every_state_and_item() {
        for (a in Activity.entries) for (fat in listOf(false, true)) for (f in 0..15) {
            val sp = Characters.get(MascotLook(hairStyle = f % 5, hat = f % 6, glasses = f % 4), fat, poseFor(a, f), f)
            assertTrue("$a $f", sp.px.count { it != 0L } > 150)
        }
        // Every curse and mood has a playlist, and scenes render a full frame.
        for (c in listOf(null) + Curse.entries) for (hour in listOf(3, 12, 18, 22)) {
            val acts = activitiesFor(setOf(MainTask.WATER), c, hour)
            assertTrue(acts.isNotEmpty())
            for (a in acts) {
                val scene = Sprite(112, 60)
                renderScene(scene, MascotLook(), c, a, 5, 1, hour)
                assertTrue("$a", scene.px.all { it != 0L })
            }
        }
        for (it in Catalog.items) {
            val sp = ItemSprites.of(it.id)
            val expectedW = if (it.isExtreme) 16 else 16 * it.width
            assertEquals(it.id, expectedW, sp.w)
            assertTrue(it.id, sp.px.count { p -> p != 0L } > 20)
        }
    }

    // ---- Health Connect ----

    @Test fun health_data_ticks_and_verifies_tasks_once() {
        var s = base()
        s = Game.addSideQuest(s, "10.000 adım", 5, autoSteps = 10_000)
        val q = s.sideQuests.single()
        val h = HealthDay(sleepMinutes = 470, exerciseMinutes = 35, steps = 11_200, waterMl = 1200)
        val o = Game.applyHealth(s, day1, h, at(day1))
        s = o.state
        val d = s.day(day1)
        assertEquals(setOf(MainTask.SLEEP, MainTask.FITNESS), d.mainDone)
        assertEquals(setOf(MainTask.SLEEP, MainTask.FITNESS), d.verified)
        assertEquals(11_200, d.steps)
        assertTrue(q.id in d.sideDone)
        assertEquals(2 * (Rules.MAIN_TASK_POINTS + Rules.VERIFIED_BONUS) + Rules.SIDE_CHECK_POINTS, s.points)
        assertTrue(o.events.any { it.contains("Uyku") && it.contains("doğrulandı") })
        // Applying the same data again changes nothing.
        assertEquals(s, Game.applyHealth(s, day1, h, at(day1)).state)
        // Not enough data → no ticks; water target is 2.5 L for men.
        val none = Game.applyHealth(base(), day1, HealthDay(sleepMinutes = 400, exerciseMinutes = 10, waterMl = 2300), at(day1)).state
        assertTrue(none.day(day1).mainDone.isEmpty())
    }

    @Test fun manual_tick_then_verification_pays_only_the_bonus_and_untick_takes_it_back() {
        var s = Game.toggleMain(base(), day1, MainTask.WATER, at(day1)).state
        assertEquals(100, s.points)
        s = Game.applyHealth(s, day1, HealthDay(waterMl = 2600), at(day1)).state
        assertEquals(100 + Rules.VERIFIED_BONUS, s.points)
        assertEquals(setOf(MainTask.WATER), s.day(day1).verified)
        s = Game.toggleMain(s, day1, MainTask.WATER, at(day1)).state
        assertEquals(0, s.points)
        assertTrue(s.day(day1).verified.isEmpty())
    }

    // ---- Badges, leaderboard, cosmetics ----

    @Test fun badges_unlock_once_and_pay_reward() {
        var s = base()
        assertTrue(Badges.check(s, at(day1)).events.isEmpty())
        for (i in 0 until 7) {
            val d = day1.plusDays(i.toLong())
            s = Game.toggleMain(s, d, MainTask.FITNESS, at(d)).state
            s = Game.toggleMain(s, d, MainTask.WATER, at(d)).state
        }
        val o = Badges.check(s, at(day1.plusDays(6)))
        assertEquals(setOf("first_task", "streak_7"), o.state.badges)
        assertEquals(s.points + 50 + 300, o.state.points)
        assertTrue(Badges.check(o.state, at(day1.plusDays(6))).events.isEmpty())
        assertEquals(7, Badges.longestStreak(s))
    }

    @Test fun weekly_leaderboard_ranks_by_tasks_and_verified_bonus() {
        val wed = LocalDate.of(2026, 12, 2) // week starts Mon 30 Nov
        var s = base()
        s = Game.toggleMain(s, wed.minusDays(7), MainTask.FITNESS, at(wed)).state // last week: ignored
        s = Game.toggleMain(s, wed, MainTask.FITNESS, at(wed)).state
        s = Game.applyHealth(s, wed, HealthDay(sleepMinutes = 500), at(wed)).state
        val friend = Friend(50, "Yağmur", Gender.FEMALE, MascotLook(), remoteUid = "u",
            remoteDays = mapOf(wed.toString() to setOf(MainTask.WATER, MainTask.SUGAR), "2026-11-30" to setOf(MainTask.WATER)))
        s = s.copy(friends = listOf(friend))
        val rows = weeklyLeaderboard(s, wed.atTime(22, 0))
        assertEquals(listOf("Yağmur", "Gürhan"), rows.map { it.name })
        assertEquals(300, rows[0].score)
        assertEquals(2 * 100 + Rules.VERIFIED_BONUS, rows[1].score)
        assertTrue(rows[1].isMe)
    }

    @Test fun cosmetics_are_bought_and_worn() {
        var s = base().copy(points = 1000)
        s = Game.buyCosmetic(s, "hat:4").state
        assertEquals(100, s.points)
        assertEquals(4, s.profile!!.look.hat)
        assertTrue("hat:4" in s.cosmetics)
        assertEquals(listOf(0, 4), Cosmetics.owned(s, Cosmetics.Slot.HAT))
        assertEquals("Yeterli puan yok", Game.buyCosmetic(s, "hat:5").events.single())
        for (c in Cosmetics.all) for (f in 0..7) {
            val look = if (c.slot == Cosmetics.Slot.HAT) MascotLook(hat = c.index) else MascotLook(glasses = c.index)
            val plain = Characters.get(MascotLook(), false, Pose(), f).px
            assertFalse(c.name, plain.contentEquals(Characters.get(look, false, Pose(), f).px))
        }
    }

    @Test fun favourites_and_recent_meals() {
        var s = base()
        s = Game.addMeal(s, day1, Meal(0, "Menemen", 350, 15, 10, 25))
        s = Game.addMeal(s, day1.plusDays(1), Meal(0, "Tavuk pilav", 650, 45, 80, 15))
        s = Game.addMeal(s, day1.plusDays(1), Meal(0, "Menemen", 350, 15, 10, 25))
        assertEquals(listOf("Menemen", "Tavuk pilav"), Game.recentMeals(s, day1.plusDays(2)).map { it.name })
        s = Game.toggleFavorite(s, s.day(day1).meals.single())
        assertEquals(listOf("Menemen"), s.favorites.map { it.name })
        assertEquals(listOf("Tavuk pilav"), Game.recentMeals(s, day1.plusDays(2)).map { it.name })
        s = Game.toggleFavorite(s, s.favorites.single())
        assertTrue(s.favorites.isEmpty())
    }

    @Test fun evening_reminder_only_in_the_hour_before_nicknames() {
        var s = base() // nickname hour 20
        val d = day1
        assertNull(Reminders.message(s, d.atTime(18, 30)))
        val msg = Reminders.message(s, d.atTime(19, 10))!!
        assertTrue(msg, msg.contains("0/4") && msg.contains("20:00") && msg.contains("2 görev"))
        s = Game.toggleMain(s, d, MainTask.FITNESS, at(d)).state
        s = Game.toggleMain(s, d, MainTask.SLEEP, at(d)).state
        assertNull("safe with 2 tasks", Reminders.message(s, d.atTime(19, 10)))
        assertNull(Reminders.message(base().copy(notifications = NotificationSettings(reminders = false)), d.atTime(19, 10)))
    }

    @Test fun gym_round_trips_through_firestore_map() {
        val g = Gym(2, 3, 1, items = listOf(OwnedItem(1, "bench", 0, 1), OwnedItem(2, "wingsuit"), OwnedItem(3, "dumbbell", 4, 0)))
        val back = UserDoc.gymFromMap(UserDoc.gymToMap(g))!!
        assertEquals(g.copy(items = g.items.mapIndexed { i, it -> it.copy(uid = i.toLong()) }), back)
        assertNull(UserDoc.gymFromMap(null))
        assertTrue(UserDoc.gymFromMap(mapOf("items" to listOf("nope,1,1")))!!.items.isEmpty())
        // Demo friends get a gym too.
        assertTrue(FriendSim.gym(Friend(7, "D", Gender.MALE, MascotLook())).items.isNotEmpty())
    }
}
