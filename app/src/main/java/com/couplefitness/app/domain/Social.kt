package com.couplefitness.app.domain

import com.couplefitness.app.data.AppState
import com.couplefitness.app.data.Friend
import com.couplefitness.app.data.MascotLook
import java.time.LocalDate
import java.time.LocalDateTime

/** Hats and glasses for the mascot, bought with points. Index 0 of each slot means "none". */
object Cosmetics {
    enum class Slot { HAT, GLASSES }
    data class Def(val slot: Slot, val index: Int, val name: String, val price: Int) {
        val id get() = "${slot.name.lowercase()}:$index"
    }

    val all = listOf(
        Def(Slot.HAT, 1, "Spor Kep", 300),
        Def(Slot.HAT, 2, "Ter Bandı", 250),
        Def(Slot.HAT, 3, "Ponponlu Bere", 350),
        Def(Slot.HAT, 4, "Viking Miğferi", 900),
        Def(Slot.HAT, 5, "Şampiyon Tacı", 2500),
        Def(Slot.GLASSES, 1, "Güneş Gözlüğü", 300),
        Def(Slot.GLASSES, 2, "Çerçeveli Gözlük", 250),
        Def(Slot.GLASSES, 3, "Piksel Gözlük", 800),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
    fun of(slot: Slot) = all.filter { it.slot == slot }
    fun owned(s: AppState, slot: Slot): List<Int> = listOf(0) + of(slot).filter { it.id in s.cosmetics }.map { it.index }
}

/** Achievements: checked after every change, each pays its reward once. */
object Badges {
    class Def(
        val id: String,
        val icon: String,
        val title: String,
        val desc: String,
        val reward: Int,
        val earned: (AppState, LocalDateTime) -> Boolean,
    )

    val all = listOf(
        Def("first_task", "🌱", "İlk Adım", "İlk görevini tamamla", 50) { s, _ -> s.days.values.any { it.mainDone.isNotEmpty() } },
        Def("perfect_day", "⭐", "Kusursuz Gün", "Bir günde 4 görevin hepsi", 100) { s, _ -> s.days.values.any { it.mainDone.size >= 4 } },
        Def("streak_7", "🔥", "Haftalık Seri", "7 günlük seri", 300) { s, _ -> longestStreak(s) >= 7 },
        Def("streak_30", "🏆", "Demir İrade", "30 günlük seri", 1000) { s, _ -> longestStreak(s) >= 30 },
        Def("first_chest", "🎁", "Hazine Avcısı", "İlk sandığını aç", 100) { s, _ -> s.gym.items.isNotEmpty() },
        Def("extreme", "🪂", "Adrenalin", "İlk ekstrem eşyan", 500) { s, _ -> s.gym.items.any { Catalog.item(it.itemId).isExtreme } },
        Def("gym_up", "🏗", "Müteahhit", "Salonunu büyüt", 200) { s, _ -> s.gym.level >= 1 },
        Def("meals_20", "🍽", "Kalori Dedektifi", "20 öğün kaydet", 200) { s, _ -> s.days.values.sumOf { it.meals.size } >= 20 },
        Def("nutrition_5", "🥗", "Dengeli Tabak", "5 gün beslenme hedefini tuttur", 300) { s, _ -> s.days.values.count { it.nutritionBonusPaid } >= 5 },
        Def("verified_10", "✅", "Kanıtlı Sporcu", "Health Connect ile 10 doğrulanmış görev", 300) { s, _ -> s.days.values.sumOf { it.verified.size } >= 10 },
        Def("squad_3", "🤝", "Ekip Kurucu", "3 arkadaş ekle", 150) { s, _ -> s.friends.size >= 3 },
        Def("team_7", "💞", "Ekip Ruhu", "7 günlük ekip serisi", 500) { s, now -> s.groupStreak(now.toLocalDate(), now) >= 7 },
        Def("stylist", "🎩", "Stilist", "Maskotuna aksesuar al", 50) { s, _ -> s.cosmetics.isNotEmpty() },
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    fun check(s: AppState, now: LocalDateTime): Outcome {
        if (s.profile == null) return Outcome(s)
        val new = all.filter { it.id !in s.badges && it.earned(s, now) }
        if (new.isEmpty()) return Outcome(s)
        return Outcome(
            s.copy(badges = s.badges + new.map { it.id }, points = s.points + new.sumOf { it.reward }),
            new.map { "${it.icon} Yeni rozet: ${it.title}! +${it.reward}" },
        )
    }

    fun longestStreak(s: AppState): Int {
        val dates = s.days.values.filter { it.qualifies() }.map { LocalDate.parse(it.date) }.sorted()
        var best = 0; var run = 0; var prev: LocalDate? = null
        for (d in dates) {
            run = if (prev != null && d == prev.plusDays(1)) run + 1 else 1
            best = maxOf(best, run); prev = d
        }
        return best
    }
}

data class LeaderRow(val name: String, val look: MascotLook, val score: Int, val tasks: Int, val verified: Int, val isMe: Boolean)

/** This week's (Monday → today) ranking by completed main tasks; verified tasks count extra. */
fun weeklyLeaderboard(s: AppState, now: LocalDateTime): List<LeaderRow> {
    val p = s.profile ?: return emptyList()
    val today = now.toLocalDate()
    val dates = generateSequence(weekRange(today).start) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
    fun row(name: String, look: MascotLook, me: Boolean, done: (LocalDate) -> Int, ver: (LocalDate) -> Int): LeaderRow {
        val t = dates.sumOf(done); val v = dates.sumOf(ver)
        return LeaderRow(name, look, t * Rules.MAIN_TASK_POINTS + v * Rules.VERIFIED_BONUS, t, v, me)
    }
    val rows = listOf(row(p.name, p.look, true, { s.day(it).mainDone.size }, { s.day(it).verified.size })) +
        s.friends.map { f -> row(f.name, f.look, false, { friendDone(f, it, now).size }, { friendVerified(f, it).size }) }
    return rows.sortedWith(compareByDescending<LeaderRow> { it.score }.thenBy { !it.isMe })
}

/** Reactions you can send a friend. */
val POKES = listOf("👉", "🔥", "💪", "😴", "🍩", "👏")

fun pokeText(name: String, emoji: String) = when (emoji) {
    "👉" -> "$name seni dürttü 👉 Görevlerini yap!"
    "🔥" -> "$name: Bugün yanıyorsun 🔥"
    "💪" -> "$name sana güç gönderdi 💪"
    "😴" -> "$name: Uyan artık 😴"
    "🍩" -> "$name: O donut'u bırak 🍩"
    "👏" -> "$name seni alkışlıyor 👏"
    else -> "$name: $emoji"
}

/** A Duolingo-style "friend streak": consecutive days both of us did at least 2 tasks. */
data class PairStreak(val friend: Friend, val days: Int, val meToday: Boolean, val themToday: Boolean)

fun pairStreak(s: AppState, f: Friend, now: LocalDateTime): PairStreak {
    val today = now.toLocalDate()
    fun both(d: LocalDate) = s.day(d).qualifies() && friendDone(f, d, now).size >= Rules.MIN_TASKS_FOR_STREAK
    return PairStreak(
        f, streakEnding(today, ::both),
        s.day(today).qualifies(), friendDone(f, today, now).size >= Rules.MIN_TASKS_FOR_STREAK,
    )
}

/** Monday → Sunday of this week: true = qualifying day, null = still to come. */
fun AppState.weekFlames(today: LocalDate): List<Boolean?> =
    generateSequence(weekRange(today).start) { it.plusDays(1) }.take(7)
        .map { d -> if (d.isAfter(today)) null else day(d).qualifies() }.toList()
