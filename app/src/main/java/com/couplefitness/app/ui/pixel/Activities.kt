package com.couplefitness.app.ui.pixel

import com.couplefitness.app.data.MainTask
import com.couplefitness.app.domain.Curse

/** Everything a character can be animated doing. [moving] scenes scroll the nature backdrop. */
enum class Activity(val label: String, val emoji: String, val moving: Float = 0f) {
    WALK("Doğada yürüyüş", "🌳", 1f),
    RUN("Koşu", "🏃", 2.2f),
    LIFT("Ağırlık kaldırıyor", "🏋", 0f),
    JUMP("Jumping jack", "⭐", 0f),
    DRINK("Su içiyor", "💧", 0f),
    CHEER("Kutlama!", "🎉", 0f),
    IDLE("Mola", "🙂", 0f),
    SAD("Moral bozuk", "🌧", 0f),
    SLEEP("Uyuyor", "💤", 0f),
    YAWN("Esniyor", "🥱", 0f),
    PANT("Susuzluktan bitik", "🥵", 0f),
    EAT("Tatlı krizi", "🍩", 0f),
    WADDLE("Paytak paytak yürüyor", "🐧", 0.5f),
    // Gym equipment
    CURL("Biceps curl", "💪"),
    SQUAT("Squat", "🏋"),
    STRETCH("Yoga", "🧘"),
    CYCLE("Bisiklet", "🚴"),
    ROW("Kürek", "🚣"),
    PUNCH("Boks", "🥊"),
    PULLUP("Barfiks", "🤸"),
    FLEX("Aynada poz", "💪"),
    DANCE("Dans", "🎵"),
    CABLE("Kablo çekiş", "🏋"),
    ADMIRE("Vitrine bakıyor", "👀"),
    FALL("Düştü!", "💫"),
    WALK_FRONT("Yürüyor", "🚶"),
    WALK_BACK("Yürüyor", "🚶"),
    WALK_SIDE("Yürüyor", "🚶"),
}

/**
 * What a mascot does over the day: everyone walks, trains and drinks water;
 * a nickname (curse) swaps in its own embarrassing routine.
 */
fun activitiesFor(done: Set<MainTask>, curse: Curse?, hour: Int): List<Activity> = when (curse) {
    Curse.FAT -> listOf(Activity.WADDLE, Activity.EAT, Activity.PANT)
    Curse.SLEEPY -> listOf(Activity.SLEEP, Activity.YAWN)
    Curse.THIRSTY -> listOf(Activity.PANT, Activity.SAD, Activity.WALK)
    Curse.SUGAR -> listOf(Activity.EAT, Activity.JUMP)
    null -> buildList {
        if (hour >= 23 || hour < 6) { add(Activity.SLEEP); return@buildList }
        add(Activity.WALK)
        add(Activity.LIFT)
        add(Activity.DRINK)
        add(Activity.RUN)
        add(Activity.JUMP)
        if (done.size >= 4) add(Activity.CHEER)
        if (done.size <= 1) add(Activity.IDLE)
    }
}

/** One animation frame (about 8 per second) of [act]. */
fun poseFor(act: Activity, f: Int): Pose {
    val base = Pose()
    return when (act) {
        Activity.IDLE -> base.copy(bob = if ((f / 4) % 2 == 0) 0 else 1, eyes = if (f % 24 == 0) Eyes.CLOSED else Eyes.OPEN)
        Activity.CHEER -> {
            val up = (f / 2) % 2 == 0
            base.copy(
                bob = intArrayOf(0, -2, -4, -2)[f % 4],
                lHand = Pt(7, if (up) 7 else 9), rHand = Pt(23, if (up) 9 else 7),
                eyes = Eyes.HAPPY, mouth = Mouth.GRIN, blush = true,
            )
        }
        Activity.JUMP -> if ((f / 2) % 2 == 0) base.copy(lFoot = Pt(14, 34), rFoot = Pt(17, 34), mouth = Mouth.SMILE)
        else base.copy(bob = -2, lHand = Pt(7, 7), rHand = Pt(23, 7), lFoot = Pt(10, 34), rFoot = Pt(21, 34), mouth = Mouth.OPEN)
        Activity.LIFT -> {
            val ph = f % 8
            val y = when (ph) { 0, 1 -> 18; 2 -> 13; 3, 4, 5 -> 8; 6 -> 13; else -> 18 }
            base.copy(
                lHand = Pt(9, y), rHand = Pt(21, y), lProp = Prop.BARBELL, rProp = Prop.BARBELL,
                mouth = if (y == 8) Mouth.GRIN else Mouth.FLAT, eyes = if (y == 8) Eyes.HAPPY else Eyes.OPEN, bob = if (y == 18) 1 else 0,
            )
        }
        Activity.CURL -> {
            val left = (f / 4) % 2 == 0; val up = f % 4 in 1..2
            base.copy(
                lHand = if (left && up) Pt(10, 19) else Pt(9, 25), rHand = if (!left && up) Pt(20, 19) else Pt(22, 25),
                lProp = Prop.DUMBBELL, rProp = Prop.DUMBBELL, mouth = if (up) Mouth.GRIN else Mouth.FLAT,
            )
        }
        Activity.SQUAT -> {
            val down = (f / 3) % 2 == 1
            base.copy(
                bob = if (down) 4 else 0, feetFixed = true, lFoot = Pt(11, 34), rFoot = Pt(20, 34),
                lHand = Pt(8, 17), rHand = Pt(23, 17), lProp = Prop.BARBELL, rProp = Prop.BARBELL,
                mouth = if (down) Mouth.OPEN else Mouth.FLAT,
            )
        }
        Activity.DRINK -> {
            val ph = f % 12
            val atMouth = ph in 2..9
            base.copy(
                rHand = when { ph < 2 || ph > 10 -> Pt(22, 24); atMouth -> Pt(18, 13); else -> Pt(21, 19) },
                lHand = Pt(10, 23), rProp = Prop.BOTTLE,
                eyes = if (atMouth) Eyes.CLOSED else Eyes.HAPPY, mouth = if (atMouth) Mouth.OPEN else Mouth.SMILE,
                bob = if (atMouth) -1 else 0,
            )
        }
        Activity.WALK, Activity.WALK_SIDE -> {
            val ph = f % 4
            val sw = intArrayOf(3, 0, -3, 0)[ph]
            base.copy(
                facing = Facing.RIGHT, bob = if (ph % 2 == 1) -1 else 0,
                lFoot = Pt(15 + sw, 34), rFoot = Pt(15 - sw, 34),
                lHand = Pt(15 - sw, 25), rHand = Pt(15 + sw, 25),
            )
        }
        Activity.WADDLE -> {
            val ph = f % 4
            val sw = intArrayOf(2, 0, -2, 0)[ph]
            base.copy(
                facing = Facing.RIGHT, bob = if (ph % 2 == 1) 1 else 0, jiggle = ph % 2 == 0,
                lFoot = Pt(15 + sw, 34), rFoot = Pt(15 - sw, 34),
                lHand = Pt(12, 23), rHand = Pt(20, 23), mouth = Mouth.OPEN, eyes = Eyes.TIRED,
            )
        }
        Activity.RUN -> {
            val ph = f % 4
            val sw = intArrayOf(5, 2, -5, 2)[ph]
            base.copy(
                facing = Facing.RIGHT, bob = intArrayOf(-2, 0, -2, 0)[ph],
                lFoot = Pt(15 + sw, if (ph == 2) 31 else 34), rFoot = Pt(15 - sw, if (ph == 0) 31 else 34),
                lHand = Pt(15 - sw, 21), rHand = Pt(16 + sw, 21), mouth = Mouth.OPEN,
            )
        }
        Activity.WALK_FRONT, Activity.WALK_BACK -> {
            val ph = f % 4
            base.copy(
                facing = if (act == Activity.WALK_BACK) Facing.BACK else Facing.FRONT,
                bob = if (ph % 2 == 1) -1 else 0,
                lFoot = Pt(13, if (ph == 0) 33 else 34), rFoot = Pt(18, if (ph == 2) 33 else 34),
                lHand = Pt(9, if (ph == 2) 24 else 25), rHand = Pt(22, if (ph == 0) 24 else 25),
            )
        }
        Activity.SAD -> base.copy(bob = 1, eyes = if (f % 16 < 2) Eyes.CLOSED else Eyes.OPEN, mouth = Mouth.SAD, brows = true, lHand = Pt(10, 26), rHand = Pt(21, 26))
        Activity.SLEEP -> base.copy(lying = true, eyes = Eyes.CLOSED, mouth = if ((f / 6) % 2 == 0) Mouth.FLAT else Mouth.OPEN, lHand = Pt(10, 23), rHand = Pt(21, 23))
        Activity.YAWN -> {
            val ph = f % 16
            val yawning = ph in 4..11
            base.copy(
                eyes = if (yawning) Eyes.CLOSED else Eyes.TIRED, mouth = if (yawning) Mouth.YAWN else Mouth.FLAT,
                lHand = if (yawning) Pt(8, 6) else Pt(9, 25), rHand = if (yawning) Pt(23, 6) else Pt(22, 25), bob = if (yawning) -1 else 1,
            )
        }
        Activity.PANT -> base.copy(
            bob = if (f % 2 == 0) 2 else 3, eyes = Eyes.TIRED, mouth = Mouth.TONGUE,
            lHand = Pt(12, 28), rHand = Pt(19, 28), feetFixed = true, lFoot = Pt(12, 34), rFoot = Pt(19, 34),
        )
        Activity.EAT -> {
            val bite = (f / 2) % 3 == 0
            base.copy(
                rHand = if (bite) Pt(18, 13) else Pt(21, 18), rProp = Prop.DONUT, lHand = Pt(10, 24),
                eyes = Eyes.HAPPY, mouth = if (bite) Mouth.OPEN else Mouth.CHOCO, blush = true, jiggle = f % 2 == 0,
            )
        }
        Activity.STRETCH -> {
            val leftLeg = (f / 8) % 2 == 0
            base.copy(
                lHand = Pt(14, 2), rHand = Pt(16, 2), eyes = Eyes.CLOSED, mouth = Mouth.SMILE,
                lFoot = if (leftLeg) Pt(17, 30) else Pt(15, 34), rFoot = if (leftLeg) Pt(16, 34) else Pt(14, 30),
                bob = if (f % 8 < 4) 0 else -1,
            )
        }
        Activity.CYCLE -> {
            val ph = f % 4
            val pedal = arrayOf(Pt(19, 33), Pt(17, 35), Pt(14, 33), Pt(17, 31))
            base.copy(
                facing = Facing.RIGHT, bob = 1, feetFixed = true, handsFixed = true,
                lFoot = pedal[(ph + 2) % 4], rFoot = pedal[ph], lHand = Pt(23, 20), rHand = Pt(24, 20), mouth = Mouth.OPEN,
            )
        }
        Activity.ROW -> {
            val pull = (f / 2) % 2 == 0
            base.copy(
                facing = Facing.RIGHT, bob = if (pull) 3 else 4, feetFixed = true, handsFixed = true,
                lFoot = Pt(if (pull) 25 else 22, 34), rFoot = Pt(if (pull) 26 else 23, 34),
                lHand = Pt(if (pull) 18 else 25, 24), rHand = Pt(if (pull) 19 else 26, 24), mouth = if (pull) Mouth.GRIN else Mouth.FLAT,
            )
        }
        Activity.PUNCH -> {
            val ph = f % 4
            base.copy(
                facing = Facing.RIGHT, lFoot = Pt(12, 34), rFoot = Pt(18, 34),
                rHand = if (ph == 1) Pt(26, 18) else Pt(19, 18), lHand = if (ph == 3) Pt(25, 19) else Pt(18, 20), mouth = if (ph % 2 == 1) Mouth.GRIN else Mouth.FLAT,
            )
        }
        Activity.PULLUP -> {
            val up = (f / 3) % 2 == 1
            base.copy(
                bob = if (up) -6 else -1, handsFixed = true, lHand = Pt(8, 3), rHand = Pt(22, 3), lProp = Prop.PULLBAR,
                lFoot = Pt(14, 33), rFoot = Pt(17, 33), mouth = if (up) Mouth.GRIN else Mouth.OPEN,
            )
        }
        Activity.CABLE -> {
            val down = (f / 3) % 2 == 1
            base.copy(lHand = Pt(10, if (down) 15 else 4), rHand = Pt(20, if (down) 15 else 4), mouth = if (down) Mouth.GRIN else Mouth.FLAT)
        }
        Activity.FLEX -> if ((f / 6) % 2 == 0)
            base.copy(lHand = Pt(6, 11), rHand = Pt(24, 11), eyes = Eyes.HAPPY, mouth = Mouth.GRIN, blush = true)
        else base.copy(lHand = Pt(13, 24), rHand = Pt(18, 24), eyes = Eyes.OPEN, mouth = Mouth.SMILE, bob = -1)
        Activity.DANCE -> {
            val ph = f % 8
            base.copy(
                bob = if (ph % 2 == 0) 0 else -2,
                lHand = if (ph < 4) Pt(7, 8) else Pt(9, 24), rHand = if (ph < 4) Pt(22, 24) else Pt(23, 8),
                lFoot = Pt(if (ph < 4) 11 else 13, 34), rFoot = Pt(if (ph < 4) 18 else 20, 34), eyes = Eyes.HAPPY, mouth = Mouth.GRIN,
            )
        }
        Activity.ADMIRE -> base.copy(facing = Facing.BACK, bob = if ((f / 6) % 2 == 0) 0 else -1, lHand = Pt(10, 26), rHand = Pt(21, 26))
        Activity.FALL -> base.copy(lying = true, eyes = Eyes.DIZZY, mouth = Mouth.OPEN, lHand = Pt(6, 14), rHand = Pt(24, 28), lFoot = Pt(10, 34), rFoot = Pt(22, 32))
    }
}

