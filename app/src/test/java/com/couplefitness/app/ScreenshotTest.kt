package com.couplefitness.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.couplefitness.app.ai.AiReply
import com.couplefitness.app.ai.ChatMsg
import com.couplefitness.app.ai.FoodItem
import com.couplefitness.app.ai.MealAi
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
import com.couplefitness.app.ui.theme.LocalAnimate
import com.couplefitness.app.ui.pixel.Activity
import androidx.compose.foundation.layout.fillMaxWidth
import com.couplefitness.app.ui.theme.RetroTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

/** Renders each screen with realistic data and saves a PNG under app/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val now = LocalDateTime.of(2026, 12, 4, 21, 30)
    private val today = now.toLocalDate()

    /** A fake AI that asks one question, then answers. */
    private class FakeAi : MealAi {
        override suspend fun ask(history: List<ChatMsg>): AiReply =
            if (history.last().image != null) AiReply.Result(
                listOf(FoodItem("Izgara köfte", "6 adet", 380, 30, 4, 27), FoodItem("Pilav", "1 kepçe", 210, 4, 44, 3), FoodItem("Çoban salata", "1 kase", 60, 2, 9, 2)),
                "Fotoğraftaki tabağa göre orta porsiyon varsaydım.",
            )
            else if (history.count { it.fromUser } < 2) AiReply.Question("Menemen kaç yumurtalıydı, yağ mı tereyağı mı kullandın?")
            else AiReply.Result(
                listOf(FoodItem("Menemen", "2 yumurta, 1 yk tereyağı", 290, 15, 9, 22), FoodItem("Ekmek", "1 dilim", 80, 3, 15, 1)),
                "Orta boy domates ve biber varsaydım.",
            )
    }

    internal fun richState(): AppState {
        val t = calcTargets(Gender.MALE, 31, 182, 92.0, ActivityLevel.MODERATE, Goal.LOSE)
        var s = AppState(
            profile = Profile("Gürhan", Gender.MALE, 31, 182, 92.0, ActivityLevel.MODERATE, Goal.LOSE, t.kcal, t.protein, t.carbs, t.fat, MascotLook(1, 0, 2, 1)),
            points = 2350,
        )
        val r = Random(7)
        // Three weeks of history
        for (i in 20 downTo 1) {
            val d = today.minusDays(i.toLong())
            val tasks = MainTask.entries.filter { r.nextDouble() < if (i < 6) 0.9 else 0.55 }
            tasks.forEach { s = Game.toggleMain(s, d, it, d.atTime(20, 0)).state }
            s = Game.addMeal(s, d, Meal(0, "Gün", (t.kcal * (0.85 + r.nextDouble() * 0.3)).toInt(), t.protein, t.carbs, t.fat))
        }
        s = Game.settlePastDays(s, today).state
        s = Game.toggleMain(s, today, MainTask.WATER, now).state // only 1 task → nickname after 20:00
        s = Game.addSideQuest(s, "Yoga yap", 3)
        s = Game.addSideQuest(s, "20 sayfa kitap oku", 7)
        s = Game.addSideQuest(s, "10.000 adım", 4)
        s = Game.toggleSide(s, today, s.sideQuests[0].id).state
        s = Game.addFriend(s, "Yağmur", Gender.FEMALE, Random(3))
        s = Game.addFriend(s, "Deniz", Gender.MALE, Random(11))
        s = Game.addFriend(s, "Ece", Gender.FEMALE, Random(5))
        s = Game.addMeal(s, today, Meal(0, "Yulaf, muz", 420, 18, 70, 9, "Kahvaltı"))
        s = Game.addMeal(s, today, Meal(0, "Tavuk pilav", 650, 45, 80, 15, "Öğle"))
        // Gym content
        s = s.copy(points = 99999)
        s = Game.upgradeGym(s).state
        listOf("treadmill", "bench", "squat_rack", "dumbbell", "kettlebell", "plant", "punching_bag", "yoga_mat", "water_cooler", "mirror", "bike", "trophy")
            .forEach { s = Game.buyItem(s, it).state }
        val pos = listOf(0 to 0, 3 to 0, 6 to 0, 0 to 2, 1 to 2, 9 to 0, 9 to 3, 3 to 3, 8 to 0, 5 to 1, 0 to 4, 6 to 4)
        s.gym.items.forEachIndexed { i, it -> if (i < pos.size - 1) s = Game.place(s, it.uid, pos[i].first, pos[i].second) }
        listOf("paraglider", "wingsuit", "snowboard", "downhill_bike").forEach { id ->
            s = s.copy(gym = s.gym.copy(items = s.gym.items + OwnedItem(s.nextId, id)), nextId = s.nextId + 1)
        }
        // Badges already earned by this history (so no "new badge" snackbar covers the screen).
        s = Badges.check(s, now).state
        return s.copy(points = 2350, chests = listOf(ChestTier.BRONZE, ChestTier.SILVER, ChestTier.SILVER, ChestTier.GOLD))
    }

    private fun model(s: AppState?) = AppModel(null, s ?: AppState(), clock = { now }, rnd = Random(1), aiFactory = { _, _ -> FakeAi() })

    private fun show(m: AppModel, tab: Tab = Tab.HOME) {
        rule.setContent {
            CompositionLocalProvider(LocalAnimate provides false) { RetroTheme { App(m, tab) } }
        }
        rule.waitForIdle()
    }

    @Test fun onboarding() {
        show(model(null))
        rule.onNodeWithText("Adın").performTextInput("Yağmur")
        rule.onNodeWithText("Yaş").performTextInput("28")
        rule.onNodeWithText("Boy (cm)").performTextInput("165")
        rule.onNodeWithText("Kilo (kg)").performTextInput("60")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/01_onboarding.png")
        rule.onNodeWithText("BAŞLA!").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("FIT PALS").assertExists()
        rule.onRoot().captureRoboImage("../docs/screenshots/02_home_new_user.png")
    }

    @Test fun home_with_friends_and_nickname() {
        val m = model(richState())
        show(m)
        // 21:30 with only 1 task done → one of the nicknames is shown
        val nick = Curse.entries.map { "${it.adjective} Gürhan" }
        assertTrue(nick.any { rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() })
        rule.onRoot().captureRoboImage("../docs/screenshots/03_home.png")
        // Tick two tasks → nickname disappears, points go up
        val before = m.state.value.points
        rule.onNodeWithTag("task_FITNESS").performClick()
        rule.onNodeWithTag("task_SLEEP").performClick()
        rule.waitForIdle()
        assertEquals(before + 200, m.state.value.points)
        rule.onNodeWithText("Gürhan").assertExists()
        rule.onRoot().captureRoboImage("../docs/screenshots/04_home_after_ticks.png")
        rule.onNodeWithTag("task_SUGAR").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/05_home_all_done.png")
    }

    @Test fun side_quests_page() {
        val m = model(richState())
        show(m)
        rule.onNodeWithText("YAN GÖREVLER").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Yoga yap").assertExists()
        rule.onRoot().captureRoboImage("../docs/screenshots/06_side_quests.png")
    }

    @Test fun meal_chat_flow() {
        val m = model(richState())
        show(m)
        rule.onNodeWithTag("mealInput").performTextInput("menemen ve ekmek")
        rule.onNodeWithContentDescription("Gönder").performClick()
        rule.waitUntil(5000) { m.chat.value.messages.size == 2 }
        rule.waitForIdle()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/07_meal_question.png")
        m.sendMealMessage("2 yumurta, tereyağı")
        rule.waitUntil(5000) { m.chat.value.result != null }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/08_meal_result.png")
        val kcalBefore = m.state.value.day(today).totals().kcal
        rule.onNodeWithText("Akşam").performClick()
        rule.waitForIdle()
        assertEquals(kcalBefore + 370, m.state.value.day(today).totals().kcal)
    }

    @Test fun calendar() {
        show(model(richState()), Tab.CALENDAR)
        rule.onRoot().captureRoboImage("../docs/screenshots/09_calendar.png")
    }

    @Test fun gym() {
        val m = model(richState())
        show(m, Tab.GYM)
        rule.onRoot().captureRoboImage("../docs/screenshots/10_gym.png")
        val stored = m.state.value.gym.items.count { it.x == null }
        rule.onNodeWithText("Bronz x1").performScrollTo().performClick()
        // The dialog waits ~1s (shake animation) on the main looper; advance Robolectric's clock.
        repeat(20) { if (m.state.value.chests.size > 3) { rule.mainClock.advanceTimeBy(100); org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle() } }
        rule.waitForIdle()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/11_chest_open.png")
        assertEquals(stored + 1, m.state.value.gym.items.count { it.x == null })
        assertTrue(m.state.value.chests.size == 3)
    }

    @Test fun shop_and_profile() {
        show(model(richState()), Tab.SHOP)
        rule.onRoot().captureRoboImage("../docs/screenshots/12_shop.png")
    }

    @Test fun profile() {
        show(model(richState()), Tab.PROFILE)
        rule.onRoot().captureRoboImage("../docs/screenshots/13_profile.png")
    }

    @Test fun mascot_states() {
        rule.setContent {
            CompositionLocalProvider(LocalAnimate provides false) {
                RetroTheme {
                    androidx.compose.material3.Surface(color = com.couplefitness.app.ui.theme.Retro.bg) {
                        androidx.compose.foundation.layout.FlowRow(
                            androidx.compose.ui.Modifier.padding(8.dp),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                        ) {
                            val look = MascotLook(1, 1, 0, 0)
                            com.couplefitness.app.ui.MascotBox(look, null, 0, "0-1 görev", 110.dp)
                            com.couplefitness.app.ui.MascotBox(look, null, 1, "2-3 görev", 110.dp)
                            com.couplefitness.app.ui.MascotBox(look, null, 2, "4/4 görev", 110.dp)
                            Curse.entries.forEach { c -> com.couplefitness.app.ui.MascotBox(look, c, 0, displayName("Gürhan", c), 110.dp) }
                            Cosmetics.all.forEach { c ->
                                val l = if (c.slot == Cosmetics.Slot.HAT) look.copy(hat = c.index) else look.copy(glasses = c.index)
                                com.couplefitness.app.ui.MascotBox(l, null, 1, c.name, 110.dp)
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/00_mascot_states.png")
    }

    @Test fun friend_sync_screens() {
        val b = FakeBackend()
        // A real friend already on the backend
        val friend = AppModel(null, AppState(profile = richState().profile!!.copy(name = "Yağmur", gender = Gender.FEMALE, look = MascotLook(0, 3, 1, 5)),
            sync = SyncSettings(firebaseConfig = "{fake}")), clock = { now }, syncFactory = { FakeSync(b, "u-y", Random(2)) })
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
        friend.toggleMain(MainTask.FITNESS); friend.toggleMain(MainTask.WATER); friend.toggleMain(MainTask.SLEEP)
        val friendCode = (friend.syncStatus.value as SyncStatus.Online).code

        val base = richState().let { it.copy(friends = emptyList(), sync = SyncSettings(firebaseConfig = "{fake}")) }
        val m = AppModel(null, base, clock = { now }, rnd = Random(1), aiFactory = { _, _ -> FakeAi() }, syncFactory = { FakeSync(b, "u-g", Random(1)) })
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue(m.syncStatus.value.toString(), m.syncStatus.value is SyncStatus.Online)
        show(m)
        // A text field inside a dialog never lets Robolectric go idle (cursor blink), so drive the clock by hand.
        rule.mainClock.autoAdvance = false
        fun step() = repeat(10) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS)
            rule.mainClock.advanceTimeByFrame()
        }
        rule.onNodeWithText("Arkadaş ekle").performClick()
        step()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/14_add_friend_code.png")
        rule.onNodeWithTag("friendCodeInput").performTextInput(friendCode)
        step()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/14_add_friend_code.png")
        rule.onNodeWithText("Ekle").performClick()
        repeat(6) { step() }
        rule.mainClock.autoAdvance = true
        assertEquals(listOf("Yağmur"), m.state.value.friends.map { it.name })
        assertEquals(3, friendDone(m.state.value.friends.single(), today, now).size)
        rule.onNodeWithText("Yağmur").assertExists()
        rule.onRoot().captureRoboImage("../docs/screenshots/15_home_real_friend.png")
    }

    @Test fun profile_sync_section() {
        show(model(richState()), Tab.PROFILE)
        rule.onNodeWithText("Tüm verileri sıfırla").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/16_profile_sync.png")
    }

    /** A fake meal photo: a plate with köfte, rice and salad. */
    private fun platePhoto(): ByteArray {
        val bmp = android.graphics.Bitmap.createBitmap(320, 220, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint().apply { isAntiAlias = true }
        c.drawColor(0xFF8D6E63.toInt())
        p.color = 0xFFF5F5F5.toInt(); c.drawCircle(160f, 110f, 100f, p)
        p.color = 0xFFFFF8E1.toInt(); c.drawCircle(120f, 120f, 45f, p)
        p.color = 0xFF6D4C41.toInt(); listOf(170f to 80f, 200f to 95f, 185f to 125f, 215f to 135f, 160f to 150f, 200f to 160f).forEach { (x, y) -> c.drawCircle(x, y, 14f, p) }
        p.color = 0xFFE53935.toInt(); c.drawCircle(140f, 60f, 10f, p)
        p.color = 0xFF43A047.toInt(); c.drawCircle(115f, 70f, 9f, p)
        return java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    private class FakeHealth(val day: HealthDay) : com.couplefitness.app.health.HealthSource {
        override fun available() = true
        override suspend fun hasPermissions() = true
        override suspend fun read(date: LocalDate) = if (date == LocalDate.of(2026, 12, 4)) day else HealthDay()
    }

    @Test fun photo_meal_and_quick_add() {
        var st = richState()
        st = Game.toggleFavorite(st, Meal(0, "Yulaf, muz", 420, 18, 70, 9))
        val m = model(st)
        show(m)
        m.sendMealPhoto(platePhoto())
        rule.waitUntil(5000) { m.chat.value.result != null }
        rule.onNodeWithText("Öğle", substring = false).assertDoesNotExist() // sheet not open yet
        rule.onNodeWithText("🍽", substring = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Izgara köfte", substring = true).assertExists()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/17_photo_meal.png")
        val before = m.state.value.day(today).meals.size
        rule.onNodeWithText("★ Yulaf, muz · 420").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(before + 1, m.state.value.day(today).meals.size)
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/18_quick_add.png")
    }

    @Test fun friend_reactions_and_gym_visit() {
        val m = model(richState())
        show(m)
        rule.onNodeWithText("Yağmur", substring = true).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("poke_💪").performClick()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/19_friend_detail.png")
        rule.onNodeWithText("🏋 Salonunu ziyaret et").performClick()
        rule.waitForIdle()
        rule.onRoot(useUnmergedTree = true).captureRoboImage("../docs/screenshots/20_friend_gym.png")
        rule.onNodeWithText("Kapat").performClick()
        // The demo friend answers with a reaction bubble a moment later.
        rule.mainClock.advanceTimeBy(3000)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        rule.waitForIdle()
        val yagmur = m.state.value.friends.first { it.name == "Yağmur" }
        assertTrue(m.bubbles.value.containsKey(yagmur.id))
        rule.onRoot().captureRoboImage("../docs/screenshots/21_reaction_bubble.png")
    }

    @Test fun leaderboard() {
        show(model(richState()), Tab.STREAK)
        rule.onNodeWithTag("leaderboard").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/22_leaderboard.png")
    }

    @Test fun health_verified_tasks_and_cosmetics() {
        var st = richState().copy(points = 5000)
        st = Game.buyCosmetic(st, "hat:5").state
        st = Game.buyCosmetic(st, "glasses:1").state
        st = st.copy(healthConnect = true)
        val m = AppModel(null, st, clock = { now }, rnd = Random(1), aiFactory = { _, _ -> FakeAi() },
            health = FakeHealth(HealthDay(sleepMinutes = 492, exerciseMinutes = 41, steps = 10_450, waterMl = 1500)))
        org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
        show(m)
        rule.waitForIdle()
        assertEquals(setOf(MainTask.SLEEP, MainTask.FITNESS), m.state.value.day(today).verified)
        rule.onAllNodesWithText("✓ Health Connect ile doğrulandı").assertCountEquals(2)
        rule.onRoot().captureRoboImage("../docs/screenshots/23_home_verified.png")
    }

    @Test fun profile_badges_google_health() {
        val m = AppModel(null, richState(), clock = { now }, rnd = Random(1), aiFactory = { _, _ -> FakeAi() },
            health = FakeHealth(HealthDay()))
        show(m, Tab.PROFILE)
        rule.onNodeWithTag("badges").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/24_profile_badges.png")
        rule.onNodeWithText("Health Connect'i bağla").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/25_profile_google_health.png")
    }

    @Test fun shop_cosmetics() {
        val m = model(richState())
        show(m, Tab.SHOP)
        rule.onNodeWithTag("cosmetic_hat:4").performClick()
        rule.waitForIdle()
        assertEquals(4, m.state.value.profile!!.look.hat)
        rule.onRoot().captureRoboImage("../docs/screenshots/26_shop_cosmetics.png")
    }

    @Test fun mascot_activities() {
        val look = MascotLook(1, 0, 2, 1)
        val acts = listOf(
            Activity.WALK to null, Activity.RUN to null, Activity.LIFT to null, Activity.DRINK to null,
            Activity.JUMP to null, Activity.CHEER to null, Activity.SAD to null, Activity.SLEEP to Curse.SLEEPY,
            Activity.WADDLE to Curse.FAT, Activity.EAT to Curse.SUGAR, Activity.PANT to Curse.THIRSTY, Activity.YAWN to Curse.SLEEPY,
        )
        rule.setContent {
            CompositionLocalProvider(LocalAnimate provides false) {
                RetroTheme {
                    androidx.compose.material3.Surface(color = com.couplefitness.app.ui.theme.Retro.bg) {
                        androidx.compose.foundation.layout.Column(
                            androidx.compose.ui.Modifier.padding(6.dp),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                        ) {
                            acts.chunked(2).forEachIndexed { row, pair ->
                                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                                    pair.forEachIndexed { i, (a, c) ->
                                        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.weight(1f)) {
                                            com.couplefitness.app.ui.PixelScene(
                                                look.copy(hairStyle = (row * 2 + i) % 5, shirt = (row * 2 + i) % 7), c, a, row * 2 + i,
                                                if (row == 3 && i == 0) 21 else if (row == 2) 18 else 12, 112, 60, 3 + row * 5 + i * 2,
                                                androidx.compose.ui.Modifier.fillMaxWidth().border(3.dp, com.couplefitness.app.ui.theme.Retro.red),
                                            )
                                            androidx.compose.material3.Text("${a.emoji} ${a.label}", color = com.couplefitness.app.ui.theme.Retro.ink, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/27_mascot_activities.png")
    }

    @Test fun streak_page() {
        val m = model(richState())
        show(m, Tab.STREAK)
        rule.onNodeWithTag("streakScreen").assertExists()
        rule.onRoot().captureRoboImage("../docs/screenshots/28_streak.png")
        rule.onNodeWithTag("friendStreaks").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("../docs/screenshots/29_friend_streaks.png")
        // A friend who hasn't done 2 tasks yet gets a "dürt" button.
        val waiting = m.state.value.friends.filter { !pairStreak(m.state.value, it, now).themToday }
        waiting.firstOrNull()?.let { f ->
            rule.onNodeWithTag("streakPoke_${f.id}").performScrollTo().performClick()
            rule.waitForIdle()
            assertTrue(m.toasts.value.any { it.contains(f.name) })
        }
        m.state.value.friends.filter { it !in waiting }.forEach { rule.onNodeWithTag("streakPoke_${it.id}").assertDoesNotExist() }
    }

    @Test fun gym_npcs_visitor_and_fall() {
        val s = richState()
        val sim = com.couplefitness.app.gym.GymSim(s.gym, seed = 3)
        sim.step(30_000)
        sim.setVisitors(listOf(com.couplefitness.app.gym.Visitor("u-y", "Yağmur", s.friends[0].look)))
        sim.step(12_000)
        var fell = false
        repeat(200) { if (!fell) { fell = sim.forceFall(); if (!fell) sim.step(200) } }
        assertTrue(fell)
        sim.step(400)
        val tick = androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalAnimate provides false) {
                RetroTheme {
                    androidx.compose.material3.Surface(color = com.couplefitness.app.ui.theme.Retro.bg) {
                        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(8.dp)) {
                            com.couplefitness.app.ui.screens.GymRoom(s.gym, sim, tick, null, androidx.compose.ui.Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertTrue(sim.npcs.any { it.isVisitor })
        assertTrue(sim.npcs.any { it.state == com.couplefitness.app.gym.NpcState.FALLEN })
        rule.onRoot().captureRoboImage("../docs/screenshots/30_gym_visitor_fall.png")
    }

    @Test fun sandbox_edition() {
        val base = richState().let { it.copy(points = 0, chests = emptyList(), gym = com.couplefitness.app.data.Gym(), friends = emptyList()) }
        val m = AppModel(null, base, clock = { now }, rnd = Random(1), aiFactory = { _, _ -> FakeAi() }, sandbox = true)
        assertEquals(com.couplefitness.app.domain.Sandbox.POINTS, m.state.value.points)
        show(m, Tab.GYM)
        rule.onRoot().captureRoboImage("../docs/screenshots/31_sandbox_gym.png")
        rule.onNodeWithText("Profil").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("sandboxPanel").assertExists()
        m.buyChest(ChestTier.GOLD)
        rule.onNodeWithText("Puanı doldur").performClick()
        rule.waitForIdle()
        assertEquals(com.couplefitness.app.domain.Sandbox.POINTS, m.state.value.points)
        rule.onRoot().captureRoboImage("../docs/screenshots/32_sandbox_profile.png")
    }
}
