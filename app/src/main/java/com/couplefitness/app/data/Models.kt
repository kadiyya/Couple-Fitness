package com.couplefitness.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class Gender { MALE, FEMALE }

@Serializable
enum class ActivityLevel(val factor: Double, val label: String) {
    SEDENTARY(1.2, "Hareketsiz"),
    LIGHT(1.375, "Az hareketli"),
    MODERATE(1.55, "Orta"),
    ACTIVE(1.725, "Çok hareketli"),
}

@Serializable
enum class Goal(val kcalDelta: Int, val label: String) {
    LOSE(-450, "Kilo vermek"),
    MAINTAIN(0, "Korumak"),
    GAIN(300, "Kilo almak"),
}

/** Mascot look. Every field indexes a palette in [com.couplefitness.app.ui.pixel.MascotPalette]. */
@Serializable
data class MascotLook(
    val skin: Int = 1,
    val hair: Int = 0,
    val hairStyle: Int = 0,
    val shirt: Int = 0,
    /** Cosmetic hat, 0 = none. See [com.couplefitness.app.domain.Cosmetics]. */
    val hat: Int = 0,
    /** Cosmetic glasses, 0 = none. */
    val glasses: Int = 0,
)

@Serializable
data class Profile(
    val name: String,
    val gender: Gender,
    val age: Int,
    val heightCm: Int,
    val weightKg: Double,
    val activity: ActivityLevel = ActivityLevel.MODERATE,
    val goal: Goal = Goal.MAINTAIN,
    val calorieTarget: Int,
    val proteinTarget: Int,
    val carbTarget: Int,
    val fatTarget: Int,
    val look: MascotLook = MascotLook(),
    /** After this hour, a player who has done fewer than 2 main tasks gets a nickname. */
    val nicknameHour: Int = 20,
)

/** The four daily main tasks. */
@Serializable
enum class MainTask { FITNESS, WATER, SLEEP, SUGAR }

@Serializable
data class SideQuest(
    val id: Long,
    val title: String,
    /** Required completions per week (1..7). 7 = every day. */
    val timesPerWeek: Int,
    /** If set, Health Connect ticks this quest automatically once the day's steps reach it. */
    val autoSteps: Int? = null,
)

@Serializable
data class Meal(
    val id: Long,
    val name: String,
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val type: String = "Öğün",
)

@Serializable
data class DayLog(
    val date: String, // ISO yyyy-MM-dd
    val mainDone: Set<MainTask> = emptySet(),
    val sideDone: Set<Long> = emptySet(),
    val meals: List<Meal> = emptyList(),
    /** True once the +20 calorie/macro bonus was paid for this day. */
    val nutritionBonusPaid: Boolean = false,
    /** Chest tier earned this day, if any (for calendar). */
    val chestEarned: ChestTier? = null,
    /** Main tasks confirmed by Health Connect data (shown with a "✓ doğrulandı" mark). */
    val verified: Set<MainTask> = emptySet(),
    /** Steps that day, from Health Connect. */
    val steps: Int? = null,
)

@Serializable
enum class ChestTier(val label: String, val price: Int) {
    BRONZE("Bronz Sandık", 400),
    SILVER("Gümüş Sandık", 900),
    GOLD("Altın Sandık", 1800),
}

@Serializable
enum class Rarity(val label: String) { COMMON("Sıradan"), RARE("Nadir"), EPIC("Epik"), EXTREME("Ekstrem") }

@Serializable
data class OwnedItem(
    val uid: Long,
    val itemId: String,
    /** Grid position in the gym; null = in storage. Extreme items use showcase slots instead. */
    val x: Int? = null,
    val y: Int? = null,
)

@Serializable
data class Gym(
    val level: Int = 0,
    val wallColor: Int = 0,
    val floorColor: Int = 0,
    val ownedWallColors: Set<Int> = setOf(0),
    val ownedFloorColors: Set<Int> = setOf(0),
    val items: List<OwnedItem> = emptyList(),
)

@Serializable
data class Friend(
    val id: Long,
    val name: String,
    val gender: Gender,
    val look: MascotLook,
    /** Simulated completion probability; only used for demo friends (no [remoteUid]). */
    val diligence: Double = 0.7,
    /** Firebase uid of a real friend. Null = local demo friend. */
    val remoteUid: String? = null,
    /** Real friend's ticked main tasks by ISO date, mirrored from Firebase. */
    val remoteDays: Map<String, Set<MainTask>> = emptyMap(),
    /** Real friend's Health Connect-verified tasks by ISO date. */
    val remoteVerified: Map<String, Set<MainTask>> = emptyMap(),
    /** Real friend's gym, for visiting it. */
    val remoteGym: Gym? = null,
)

@Serializable
data class SyncSettings(
    /** Content of the Firebase project's google-services.json, pasted by the user. */
    val firebaseConfig: String = "",
    val uid: String? = null,
    val friendCode: String? = null,
    /** Set once the account is linked to a Google account. */
    val googleEmail: String? = null,
)

@Serializable
enum class AiProvider {
    /** Gemini through the Firebase project (Firebase AI Logic): no API key, sign in with Google. */
    GOOGLE,
    CLAUDE,
    GEMINI,
}

@Serializable
data class AiSettings(
    val provider: AiProvider = AiProvider.GOOGLE,
    val claudeKey: String = "",
    val geminiKey: String = "",
    val claudeModel: String = "claude-opus-5-5",
    val geminiModel: String = "gemini-2.5-flash",
)

@Serializable
data class AppState(
    val profile: Profile? = null,
    val points: Int = 0,
    val days: Map<String, DayLog> = emptyMap(),
    val sideQuests: List<SideQuest> = emptyList(),
    val chests: List<ChestTier> = emptyList(),
    val gym: Gym = Gym(),
    val friends: List<Friend> = emptyList(),
    val ai: AiSettings = AiSettings(),
    val sync: SyncSettings = SyncSettings(),
    val nextId: Long = 1,
    /** Personal 3-day block counter: date of the last day a streak chest was paid. */
    val lastStreakChestDate: String? = null,
    /** Meals saved with ★ for one-tap re-adding. */
    val favorites: List<Meal> = emptyList(),
    /** Unlocked badge ids, see [com.couplefitness.app.domain.Badges]. */
    val badges: Set<String> = emptySet(),
    /** Bought cosmetic ids ("hat:1", "glasses:2"). */
    val cosmetics: Set<String> = emptySet(),
    val notifications: NotificationSettings = NotificationSettings(),
    /** Health Connect auto-verification switched on by the user. */
    val healthConnect: Boolean = false,
    /** Sandbox build: everything was unlocked once (see Sandbox.unlockAll). */
    val sandboxApplied: Boolean = false,
)

@Serializable
data class NotificationSettings(
    /** Remind me an hour before the nickname deadline if I'm below 2 tasks. */
    val reminders: Boolean = true,
    /** Friend pokes, adds, perfect days. */
    val friendAlerts: Boolean = true,
)
