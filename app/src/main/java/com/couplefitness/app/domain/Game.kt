package com.couplefitness.app.domain

import com.couplefitness.app.data.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import kotlin.random.Random

object Rules {
    const val MAIN_TASK_POINTS = 100
    const val SIDE_CHECK_POINTS = 10
    const val SIDE_WEEKLY_DONE_POINTS = 50
    const val NUTRITION_BONUS = 20
    const val MIN_TASKS_FOR_STREAK = 2
    const val CHEST_EVERY_N_DAYS = 3
    /** Extra points when Health Connect confirms a task. */
    const val VERIFIED_BONUS = 25
    /** "8 saat" with a little tolerance for falling asleep. */
    const val SLEEP_MINUTES = 465
    const val EXERCISE_MINUTES = 20
}

fun taskLabel(t: MainTask) = when (t) {
    MainTask.FITNESS -> "Fitness"
    MainTask.WATER -> "Su"
    MainTask.SLEEP -> "Uyku"
    MainTask.SUGAR -> "Şekersiz gün"
}

/** One day of Health Connect data; null = no data / no permission. */
data class HealthDay(
    val sleepMinutes: Int? = null,
    val exerciseMinutes: Int? = null,
    val steps: Int? = null,
    val waterMl: Int? = null,
)

data class Targets(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int)

fun waterLitres(gender: Gender): Double = if (gender == Gender.MALE) 2.5 else 2.0

fun mainTaskTitle(task: MainTask, gender: Gender): String = when (task) {
    MainTask.FITNESS -> "Bugün fitness yaptın mı?"
    MainTask.WATER -> "Bugün ${fmtL(waterLitres(gender))} litre su içtin mi?"
    MainTask.SLEEP -> "Dün gece 8 saat uyudun mu?"
    MainTask.SUGAR -> "Bugün şekerden ve abur cuburdan uzak durdun mu?"
}

private fun fmtL(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString().replace('.', ',')

/** Mifflin-St Jeor BMR x activity, shifted by goal; macros: protein by bodyweight, fat 27%, rest carbs. */
fun calcTargets(gender: Gender, age: Int, heightCm: Int, weightKg: Double, activity: ActivityLevel, goal: Goal): Targets {
    val bmr = 10 * weightKg + 6.25 * heightCm - 5 * age + if (gender == Gender.MALE) 5 else -161
    val kcal = maxOf(1200, ((bmr * activity.factor + goal.kcalDelta) / 10).roundToInt() * 10)
    val protein = (weightKg * if (goal == Goal.LOSE) 2.0 else 1.7).roundToInt()
    val fat = (kcal * 0.27 / 9).roundToInt()
    val carbs = maxOf(50, ((kcal - protein * 4 - fat * 9) / 4.0).roundToInt())
    return Targets(kcal, protein, carbs, fat)
}

/** Nickname adjectives and the mascot look they force. */
enum class Curse(val adjective: String, val task: MainTask) {
    FAT("Obez", MainTask.FITNESS),
    SLEEPY("Uykucu", MainTask.SLEEP),
    THIRSTY("Susuz", MainTask.WATER),
    SUGAR("Şekerci", MainTask.SUGAR),
}

fun LocalDate.key(): String = toString()

fun AppState.day(date: LocalDate): DayLog = days[date.key()] ?: DayLog(date.key())

fun DayLog.qualifies() = mainDone.size >= Rules.MIN_TASKS_FOR_STREAK

/** Which nickname (if any) a player gets: after [nicknameHour] with fewer than 2 main tasks done. */
fun curseFor(done: Set<MainTask>, date: LocalDate, now: LocalDateTime, nicknameHour: Int): Curse? {
    val pastDeadline = when {
        date.isBefore(now.toLocalDate()) -> true
        date == now.toLocalDate() -> now.hour >= nicknameHour
        else -> false
    }
    if (!pastDeadline || done.size >= Rules.MIN_TASKS_FOR_STREAK) return null
    val missed = Curse.entries.filter { it.task !in done }
    if (missed.isEmpty()) return null
    // Same nickname all day, but varies from day to day.
    return missed[Math.floorMod(date.toEpochDay().toInt() * 31 + done.size, missed.size)]
}

fun displayName(name: String, curse: Curse?): String = if (curse == null) name else "${curse.adjective} $name"

/** Consecutive qualifying days ending today (or yesterday if today does not qualify yet). */
fun streakEnding(today: LocalDate, qualifies: (LocalDate) -> Boolean): Int {
    var d = if (qualifies(today)) today else today.minusDays(1)
    var n = 0
    while (qualifies(d) && n < 3650) { n++; d = d.minusDays(1) }
    return n
}

fun AppState.personalStreak(today: LocalDate) = streakEnding(today) { day(it).qualifies() }

fun AppState.groupStreak(today: LocalDate, now: LocalDateTime): Int {
    if (friends.isEmpty()) return 0
    return streakEnding(today) { d ->
        day(d).qualifies() && friends.all { friendDone(it, d, now).size >= Rules.MIN_TASKS_FOR_STREAK }
    }
}

fun chestTierFor(groupStreak: Int): ChestTier = when {
    groupStreak >= 7 -> ChestTier.GOLD
    groupStreak >= 3 -> ChestTier.SILVER
    else -> ChestTier.BRONZE
}

fun weekRange(date: LocalDate): ClosedRange<LocalDate> {
    val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return start..start.plusDays(6)
}

fun AppState.sideCountThisWeek(questId: Long, date: LocalDate): Int {
    val r = weekRange(date)
    var d = r.start; var n = 0
    while (!d.isAfter(r.endInclusive)) { if (questId in day(d).sideDone) n++; d = d.plusDays(1) }
    return n
}

data class Totals(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int)

fun DayLog.totals() = Totals(meals.sumOf { it.kcal }, meals.sumOf { it.protein }, meals.sumOf { it.carbs }, meals.sumOf { it.fat })

fun nutritionOnTarget(t: Totals, p: Profile): Boolean {
    if (t.kcal == 0) return false
    val kcalOk = t.kcal >= p.calorieTarget * 0.9 && t.kcal <= p.calorieTarget * 1.1
    val proteinOk = t.protein >= p.proteinTarget * 0.9
    val carbOk = t.carbs <= p.carbTarget * 1.2
    val fatOk = t.fat <= p.fatTarget * 1.2
    return kcalOk && proteinOk && carbOk && fatOk
}

/** Result of an action: new state + optional events to show the user. */
data class Outcome(val state: AppState, val events: List<String> = emptyList())

object Game {

    fun toggleMain(s: AppState, date: LocalDate, task: MainTask, now: LocalDateTime): Outcome {
        val d = s.day(date)
        val adding = task !in d.mainDone
        val nd = d.copy(mainDone = if (adding) d.mainDone + task else d.mainDone - task)
        // Unticking a verified task also drops its verification bonus.
        val unverify = !adding && task in d.verified
        var st = s.copy(
            days = s.days + (date.key() to if (unverify) nd.copy(verified = nd.verified - task) else nd),
            points = maxOf(0, s.points + (if (adding) Rules.MAIN_TASK_POINTS else -Rules.MAIN_TASK_POINTS) - (if (unverify) Rules.VERIFIED_BONUS else 0)),
        )
        val events = mutableListOf<String>()
        if (adding) events += "+${Rules.MAIN_TASK_POINTS} puan"
        if (adding && date == now.toLocalDate()) {
            val chest = checkStreakChest(st, date, now)
            if (chest != null) {
                st = chest.state; events += chest.events
            }
        }
        return Outcome(st, events)
    }

    /** Every [Rules.CHEST_EVERY_N_DAYS] qualifying days in a row pays one chest. */
    private fun checkStreakChest(s: AppState, today: LocalDate, now: LocalDateTime): Outcome? {
        if (!s.day(today).qualifies()) return null
        if (s.lastStreakChestDate == today.key()) return null
        val streak = s.personalStreak(today)
        if (streak < Rules.CHEST_EVERY_N_DAYS || streak % Rules.CHEST_EVERY_N_DAYS != 0) return null
        val tier = chestTierFor(s.groupStreak(today, now))
        val d = s.day(today).copy(chestEarned = tier)
        return Outcome(
            s.copy(chests = s.chests + tier, lastStreakChestDate = today.key(), days = s.days + (today.key() to d)),
            listOf("$streak günlük seri! ${tier.label} kazandın!"),
        )
    }

    fun toggleSide(s: AppState, date: LocalDate, questId: Long): Outcome {
        val quest = s.sideQuests.firstOrNull { it.id == questId } ?: return Outcome(s)
        val before = s.sideCountThisWeek(questId, date)
        val d = s.day(date)
        val adding = questId !in d.sideDone
        val nd = d.copy(sideDone = if (adding) d.sideDone + questId else d.sideDone - questId)
        val st = s.copy(days = s.days + (date.key() to nd))
        val after = st.sideCountThisWeek(questId, date)
        var delta = if (adding) Rules.SIDE_CHECK_POINTS else -Rules.SIDE_CHECK_POINTS
        val events = mutableListOf<String>()
        if (adding && before < quest.timesPerWeek && after >= quest.timesPerWeek) {
            delta += Rules.SIDE_WEEKLY_DONE_POINTS
            events += "\"${quest.title}\" bu haftalık tamam! +${Rules.SIDE_WEEKLY_DONE_POINTS + Rules.SIDE_CHECK_POINTS}"
        } else if (!adding && before >= quest.timesPerWeek && after < quest.timesPerWeek) {
            delta -= Rules.SIDE_WEEKLY_DONE_POINTS
        } else if (adding) events += "+${Rules.SIDE_CHECK_POINTS} puan"
        return Outcome(st.copy(points = maxOf(0, st.points + delta)), events)
    }

    /**
     * Applies Health Connect data for [date]: ticks and verifies sleep / exercise / water when the data
     * shows them done, stores steps and ticks step-based side quests. Never unticks anything.
     */
    fun applyHealth(s: AppState, date: LocalDate, h: HealthDay, now: LocalDateTime): Outcome {
        val p = s.profile ?: return Outcome(s)
        val confirmed = buildList {
            if ((h.sleepMinutes ?: 0) >= Rules.SLEEP_MINUTES) add(MainTask.SLEEP)
            if ((h.exerciseMinutes ?: 0) >= Rules.EXERCISE_MINUTES) add(MainTask.FITNESS)
            if ((h.waterMl ?: 0) >= waterLitres(p.gender) * 1000 * 0.95) add(MainTask.WATER)
        }
        var st = s
        val events = mutableListOf<String>()
        for (t in confirmed) {
            if (t in st.day(date).verified) continue
            if (t !in st.day(date).mainDone) {
                val o = toggleMain(st, date, t, now)
                st = o.state; events += o.events.filterNot { it.startsWith("+") }
            }
            val d = st.day(date)
            st = st.copy(days = st.days + (date.key() to d.copy(verified = d.verified + t)), points = st.points + Rules.VERIFIED_BONUS)
            events += "✓ ${taskLabel(t)} Health Connect ile doğrulandı (+${Rules.MAIN_TASK_POINTS + Rules.VERIFIED_BONUS})"
        }
        val steps = h.steps
        if (steps != null) {
            st = st.copy(days = st.days + (date.key() to st.day(date).copy(steps = steps)))
            for (q in st.sideQuests) {
                val goal = q.autoSteps ?: continue
                if (steps >= goal && q.id !in st.day(date).sideDone) {
                    val o = toggleSide(st, date, q.id)
                    st = o.state; events += "👣 $steps adım: \"${q.title}\" tamam!"
                }
            }
        }
        return Outcome(st, events)
    }

    /** Pays the daily +20 nutrition bonus for finished days (any day before [today]). */
    fun settlePastDays(s: AppState, today: LocalDate): Outcome {
        val p = s.profile ?: return Outcome(s)
        var st = s
        val events = mutableListOf<String>()
        for ((k, d) in s.days) {
            if (d.nutritionBonusPaid || LocalDate.parse(k) >= today) continue
            if (nutritionOnTarget(d.totals(), p)) {
                st = st.copy(points = st.points + Rules.NUTRITION_BONUS, days = st.days + (k to d.copy(nutritionBonusPaid = true)))
                events += "$k beslenme hedefi tuttu: +${Rules.NUTRITION_BONUS}"
            }
        }
        return Outcome(st, events)
    }

    fun addMeal(s: AppState, date: LocalDate, meal: Meal): AppState {
        val d = s.day(date)
        return s.copy(
            days = s.days + (date.key() to d.copy(meals = d.meals + meal.copy(id = s.nextId))),
            nextId = s.nextId + 1,
        )
    }

    fun removeMeal(s: AppState, date: LocalDate, mealId: Long): AppState {
        val d = s.day(date)
        return s.copy(days = s.days + (date.key() to d.copy(meals = d.meals.filterNot { it.id == mealId })))
    }

    fun addSideQuest(s: AppState, title: String, timesPerWeek: Int, autoSteps: Int? = null): AppState =
        s.copy(sideQuests = s.sideQuests + SideQuest(s.nextId, title.trim(), timesPerWeek.coerceIn(1, 7), autoSteps?.takeIf { it > 0 }), nextId = s.nextId + 1)

    // ---- Meal shortcuts ----

    fun toggleFavorite(s: AppState, meal: Meal): AppState =
        if (s.favorites.any { it.name == meal.name }) s.copy(favorites = s.favorites.filterNot { it.name == meal.name })
        else s.copy(favorites = (listOf(meal.copy(id = 0)) + s.favorites).take(12))

    /** Distinct meals of the last [days] days, newest first, without favourites. */
    fun recentMeals(s: AppState, today: LocalDate, days: Int = 14, limit: Int = 6): List<Meal> {
        val fav = s.favorites.map { it.name }.toSet()
        return (0 until days).flatMap { s.day(today.minusDays(it.toLong())).meals.reversed() }
            .distinctBy { it.name }.filterNot { it.name in fav }.take(limit)
    }

    // ---- Mascot cosmetics ----

    fun buyCosmetic(s: AppState, id: String): Outcome {
        val def = Cosmetics.byId(id) ?: return Outcome(s)
        if (id in s.cosmetics) return Outcome(s)
        if (s.points < def.price) return Outcome(s, listOf("Yeterli puan yok"))
        val p = s.profile
        val look = p?.look?.let { if (def.slot == Cosmetics.Slot.HAT) it.copy(hat = def.index) else it.copy(glasses = def.index) }
        return Outcome(
            s.copy(points = s.points - def.price, cosmetics = s.cosmetics + id, profile = p?.copy(look = look!!)),
            listOf("${def.name} alındı ve maskotuna takıldı!"),
        )
    }

    fun removeSideQuest(s: AppState, id: Long) = s.copy(sideQuests = s.sideQuests.filterNot { it.id == id })

    // ---- Chests & shop ----

    fun buyChest(s: AppState, tier: ChestTier): Outcome {
        if (s.points < tier.price) return Outcome(s, listOf("Yeterli puan yok"))
        return Outcome(s.copy(points = s.points - tier.price, chests = s.chests + tier), listOf("${tier.label} alındı"))
    }

    fun rollChest(tier: ChestTier, rnd: Random): GymItemDef {
        val extremeChance = when (tier) { ChestTier.BRONZE -> 0.02; ChestTier.SILVER -> 0.06; ChestTier.GOLD -> 0.15 }
        val r = rnd.nextDouble()
        val rarity = if (r < extremeChance) Rarity.EXTREME else {
            val (common, rare) = when (tier) {
                ChestTier.BRONZE -> 0.80 to 0.18
                ChestTier.SILVER -> 0.55 to 0.35
                ChestTier.GOLD -> 0.25 to 0.45
            }
            val r2 = rnd.nextDouble()
            when { r2 < common -> Rarity.COMMON; r2 < common + rare -> Rarity.RARE; else -> Rarity.EPIC }
        }
        val pool = Catalog.byRarity(rarity)
        return pool[rnd.nextInt(pool.size)]
    }

    /** Opens the first chest of [tier]; returns the new state and the item that dropped. */
    fun openChest(s: AppState, tier: ChestTier, rnd: Random): Pair<AppState, GymItemDef>? {
        val idx = s.chests.indexOf(tier)
        if (idx < 0) return null
        val item = rollChest(tier, rnd)
        val chests = s.chests.toMutableList().also { it.removeAt(idx) }
        val st = s.copy(chests = chests, gym = s.gym.copy(items = s.gym.items + OwnedItem(s.nextId, item.id)), nextId = s.nextId + 1)
        return st to item
    }

    fun buyItem(s: AppState, itemId: String): Outcome {
        val def = Catalog.item(itemId)
        val price = def.shopPrice ?: return Outcome(s, listOf("Bu eşya sadece sandıktan çıkar"))
        if (s.points < price) return Outcome(s, listOf("Yeterli puan yok"))
        return Outcome(
            s.copy(points = s.points - price, gym = s.gym.copy(items = s.gym.items + OwnedItem(s.nextId, itemId)), nextId = s.nextId + 1),
            listOf("${def.name} depoya eklendi"),
        )
    }

    fun upgradeGym(s: AppState): Outcome {
        val lvl = s.gym.level
        if (lvl >= Catalog.maxLevel) return Outcome(s, listOf("Salon zaten en büyük boyutta"))
        val cost = Catalog.upgradeCosts[lvl]
        if (s.points < cost) return Outcome(s, listOf("Yeterli puan yok"))
        return Outcome(s.copy(points = s.points - cost, gym = s.gym.copy(level = lvl + 1)), listOf("Salon büyüdü: ${Catalog.levelNames[lvl + 1]}!"))
    }

    fun buyOrApplyWall(s: AppState, color: Int): Outcome {
        val g = s.gym
        if (color in g.ownedWallColors) return Outcome(s.copy(gym = g.copy(wallColor = color)))
        if (s.points < Catalog.COLOR_PRICE) return Outcome(s, listOf("Yeterli puan yok"))
        return Outcome(s.copy(points = s.points - Catalog.COLOR_PRICE, gym = g.copy(wallColor = color, ownedWallColors = g.ownedWallColors + color)), listOf("Duvar boyandı"))
    }

    fun buyOrApplyFloor(s: AppState, color: Int): Outcome {
        val g = s.gym
        if (color in g.ownedFloorColors) return Outcome(s.copy(gym = g.copy(floorColor = color)))
        if (s.points < Catalog.COLOR_PRICE) return Outcome(s, listOf("Yeterli puan yok"))
        return Outcome(s.copy(points = s.points - Catalog.COLOR_PRICE, gym = g.copy(floorColor = color, ownedFloorColors = g.ownedFloorColors + color)), listOf("Zemin yenilendi"))
    }

    /** Cells occupied by placed floor items, excluding [ignoreUid]. */
    private fun occupied(g: Gym, ignoreUid: Long?): Set<Pair<Int, Int>> = buildSet {
        for (it in g.items) {
            if (it.uid == ignoreUid || it.x == null || it.y == null) continue
            val w = Catalog.item(it.itemId).width
            for (dx in 0 until w) add(it.x + dx to it.y)
        }
    }

    fun canPlace(g: Gym, uid: Long, x: Int, y: Int): Boolean {
        val item = g.items.firstOrNull { it.uid == uid } ?: return false
        val def = Catalog.item(item.itemId)
        if (def.isExtreme) return false
        val (cols, rows) = Catalog.gridFor(g.level)
        if (x < 0 || y < 0 || y >= rows || x + def.width > cols) return false
        val occ = occupied(g, uid) + Catalog.doorFor(g.level)
        return (0 until def.width).none { (x + it to y) in occ }
    }

    fun place(s: AppState, uid: Long, x: Int, y: Int): AppState {
        if (!canPlace(s.gym, uid, x, y)) return s
        return s.copy(gym = s.gym.copy(items = s.gym.items.map { if (it.uid == uid) it.copy(x = x, y = y) else it }))
    }

    fun store(s: AppState, uid: Long): AppState =
        s.copy(gym = s.gym.copy(items = s.gym.items.map { if (it.uid == uid) it.copy(x = null, y = null) else it }))

    fun itemAt(g: Gym, x: Int, y: Int): OwnedItem? = g.items.firstOrNull { it.x != null && it.y == y && x >= it.x && x < it.x + Catalog.item(it.itemId).width }

    fun showcase(g: Gym): List<OwnedItem> = g.items.filter { Catalog.item(it.itemId).isExtreme }.take(Catalog.showcaseSlots(g.level))

    // ---- Friends ----

    fun addFriend(s: AppState, name: String, gender: Gender, rnd: Random = Random.Default): AppState {
        val look = MascotLook(
            skin = rnd.nextInt(5), hair = rnd.nextInt(6),
            hairStyle = if (gender == Gender.FEMALE) listOf(1, 3).random(rnd) else listOf(0, 2, 4).random(rnd),
            shirt = rnd.nextInt(7),
        )
        val f = Friend(s.nextId, name.trim(), gender, look, diligence = 0.55 + rnd.nextDouble() * 0.4)
        return s.copy(friends = s.friends + f, nextId = s.nextId + 1)
    }

    fun removeFriend(s: AppState, id: Long) = s.copy(friends = s.friends.filterNot { it.id == id })

    /** Adds or refreshes real (synced) friends; unknown uids become new friends. */
    fun mergeRemoteFriends(s: AppState, remote: List<RemoteUser>): AppState {
        var st = s
        for (r in remote) {
            if (r.uid == s.sync.uid) continue
            val existing = st.friends.firstOrNull { it.remoteUid == r.uid }
            st = if (existing != null) {
                st.copy(friends = st.friends.map {
                    if (it.remoteUid == r.uid) it.copy(name = r.name, gender = r.gender, look = r.look, remoteDays = r.days, remoteVerified = r.verified, remoteGym = r.gym) else it
                })
            } else {
                st.copy(friends = st.friends + Friend(st.nextId, r.name, r.gender, r.look, remoteUid = r.uid, remoteDays = r.days, remoteVerified = r.verified, remoteGym = r.gym), nextId = st.nextId + 1)
            }
        }
        return st
    }

    /** The last [days] days of my ticked main tasks, as published to friends. */
    fun recentDays(s: AppState, today: LocalDate, days: Int = 30): Map<String, Set<MainTask>> =
        (0 until days).map { today.minusDays(it.toLong()) }
            .mapNotNull { d -> s.days[d.key()]?.mainDone?.takeIf { it.isNotEmpty() }?.let { d.key() to it } }
            .toMap()

    fun recentVerified(s: AppState, today: LocalDate, days: Int = 30): Map<String, Set<MainTask>> =
        (0 until days).map { today.minusDays(it.toLong()) }
            .mapNotNull { d -> s.days[d.key()]?.verified?.takeIf { it.isNotEmpty() }?.let { d.key() to it } }
            .toMap()
}

/** A friend's profile and recent days as stored in the cloud. */
data class RemoteUser(
    val uid: String,
    val name: String,
    val gender: Gender,
    val look: MascotLook,
    val days: Map<String, Set<MainTask>>,
    val verified: Map<String, Set<MainTask>> = emptyMap(),
    val gym: Gym? = null,
)

/** Real friends report their own ticks; demo friends are simulated. */
fun friendDone(f: Friend, date: LocalDate, now: LocalDateTime): Set<MainTask> =
    if (f.remoteUid != null) f.remoteDays[date.key()].orEmpty() else FriendSim.mainDone(f, date, now)

fun friendVerified(f: Friend, date: LocalDate): Set<MainTask> = f.remoteVerified[date.key()].orEmpty()

fun friendGym(f: Friend): Gym? = if (f.remoteUid != null) f.remoteGym else FriendSim.gym(f)

/**
 * Stand-in for friend sync (demo friends). Without a backend we cannot read a friend's real check-ins,
 * so their day is simulated deterministically from (friend, date). Today's tasks "appear"
 * through the day so their mascot changes like a real friend's would.
 */
object FriendSim {
    fun mainDone(f: Friend, date: LocalDate, now: LocalDateTime): Set<MainTask> {
        if (date.isAfter(now.toLocalDate())) return emptySet()
        val rnd = Random(f.id * 1_000_003L + date.toEpochDay())
        val done = mutableSetOf<MainTask>()
        for (t in MainTask.entries) {
            val doesIt = rnd.nextDouble() < f.diligence
            val hour = 7 + rnd.nextInt(14) // time of day they tick it
            if (doesIt && (date.isBefore(now.toLocalDate()) || now.hour >= hour)) done += t
        }
        return done
    }

    /** A small deterministic gym so demo friends can be visited too. */
    fun gym(f: Friend): Gym {
        val rnd = Random(f.id * 7_919L)
        val pool = Catalog.items.filter { it.rarity == Rarity.COMMON || it.rarity == Rarity.RARE }
        val level = rnd.nextInt(2)
        val (cols, _) = Catalog.gridFor(level)
        val items = mutableListOf<OwnedItem>()
        var x = 0; var y = 1
        repeat(3 + rnd.nextInt(4)) { i ->
            val def = pool[rnd.nextInt(pool.size)]
            if (x + def.width > cols) { x = 0; y++ }
            items += OwnedItem(i.toLong(), def.id, x, y); x += def.width + rnd.nextInt(2)
        }
        if (rnd.nextDouble() < 0.5) items += OwnedItem(99, Catalog.byRarity(Rarity.EXTREME).let { it[rnd.nextInt(it.size)] }.id)
        return Gym(level, rnd.nextInt(Catalog.wallColors.size), rnd.nextInt(Catalog.floorColors.size), items = items)
    }
}
