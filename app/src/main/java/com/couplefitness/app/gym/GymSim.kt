package com.couplefitness.app.gym

import com.couplefitness.app.data.Gym
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.Catalog
import com.couplefitness.app.ui.pixel.Activity
import com.couplefitness.app.ui.pixel.Facing
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Someone really looking at a gym right now (live presence), shown as a character with a special icon. */
data class Visitor(
    val uid: String,
    val name: String,
    val look: MascotLook,
    val isMe: Boolean = false,
    /** When the visitor last checked in (epoch ms), for dropping stale presence. 0 = not tracked. */
    val seenAt: Long = 0L,
)

/** How a piece of equipment is used: what the NPC does and whether it stands on it or in front of it. */
data class ItemUse(val activity: Activity, val onItem: Boolean)

object GymUses {
    fun of(itemId: String): ItemUse? = when (itemId) {
        "dumbbell" -> ItemUse(Activity.CURL, true)
        "kettlebell" -> ItemUse(Activity.SQUAT, true)
        "yoga_mat" -> ItemUse(Activity.STRETCH, true)
        "med_ball" -> ItemUse(Activity.JUMP, true)
        "water_cooler" -> ItemUse(Activity.DRINK, false)
        "bench" -> ItemUse(Activity.LIFT, true)
        "treadmill" -> ItemUse(Activity.RUN, true)
        "bike" -> ItemUse(Activity.CYCLE, true)
        "punching_bag" -> ItemUse(Activity.PUNCH, false)
        "pullup_bar" -> ItemUse(Activity.PULLUP, true)
        "mirror" -> ItemUse(Activity.FLEX, false)
        "speaker" -> ItemUse(Activity.DANCE, false)
        "squat_rack" -> ItemUse(Activity.SQUAT, true)
        "rower" -> ItemUse(Activity.ROW, true)
        "cable" -> ItemUse(Activity.CABLE, true)
        "trophy" -> ItemUse(Activity.ADMIRE, false)
        else -> null // plants, unknown
    }
}

enum class NpcState { WALKING, USING, ADMIRING, FALLEN, RECOVERING, IDLE, GONE }

/** What the NPC will do when its current walk ends. */
internal sealed interface Goal {
    data class Use(val uid: Long, val approach: Pair<Int, Int>) : Goal
    data class Showcase(val tile: Pair<Int, Int>) : Goal
    data class Wander(val tile: Pair<Int, Int>) : Goal
    data object Leave : Goal
}

class Npc internal constructor(val id: Int, val look: MascotLook, val fat: Boolean, val visitor: Visitor?) {
    /** Feet position in tile units: (x, y) = (column + 0.5, row + 0.75) when standing in a tile. */
    var x = 0f; internal set
    var y = 0f; internal set
    var facing = Facing.BACK; internal set
    var state = NpcState.WALKING; internal set
    var activity = Activity.WALK_BACK; internal set
    /** Short pixel speech bubble kind (see [Bubble]), or null. */
    var bubble: Bubble? = null; internal set
    /** The item it stands on while using it (drawn above that item). */
    var onItemUid: Long? = null; internal set
    var ageMs = 0L; internal set
    internal var timer = 0L
    internal var path = ArrayDeque<Pair<Float, Float>>()
    internal var goal: Goal? = null
    internal var visits = 0
    internal var willFallAt = -1L
    internal var returnTo: Pair<Float, Float>? = null

    val isVisitor get() = visitor != null
    /** Animation frame (~8 per second), offset per NPC so they don't move in lockstep. */
    val frame get() = (ageMs / 125).toInt() + id * 3
}

enum class Bubble { WOW, HEART, STAR, SWEAT, THUMBS, NOTE }

/**
 * A tiny deterministic gym simulation: customers come in through the door as equipment is placed,
 * walk around items to free machines, work out, look at the showcase, sometimes (rarely) fall over,
 * and leave. Live visitors walk in too and stay while they're watching.
 */
class GymSim(gym: Gym, seed: Long = 1L, private val fallChance: Double = 0.012) {
    var gym: Gym = gym; private set
    val npcs = mutableListOf<Npc>()
    var falls = 0; private set
    /** Simulated time, drives the animation frames. */
    var timeMs = 0L; private set
    private val rnd = Random(seed)
    private var nextId = 0
    private var spawnIn = 600L
    private var visitors: List<Visitor> = emptyList()

    val cols get() = Catalog.gridFor(gym.level).first
    val rows get() = Catalog.gridFor(gym.level).second
    val door get() = Pair(cols / 2, rows - 1)

    /** Customers the gym attracts: one per usable machine, plus one for a stocked showcase. */
    val capacity: Int
        get() {
            val usable = gym.items.count { it.x != null && GymUses.of(it.itemId) != null }
            val show = if (gym.items.any { Catalog.item(it.itemId).isExtreme }) 1 else 0
            return minOf(12, usable + show)
        }

    fun setGym(g: Gym) {
        if (g == gym) return
        gym = g
        // Anyone using or walking to a moved item re-plans.
        for (n in npcs) {
            val uid = (n.goal as? Goal.Use)?.uid ?: n.onItemUid
            val item = uid?.let { u -> g.items.firstOrNull { it.uid == u && it.x != null } }
            if (uid != null && item == null || n.x > cols || n.y > rows + 1) {
                n.onItemUid = null; n.bubble = null
                n.x = n.x.coerceIn(0.5f, cols - 0.5f); n.y = n.y.coerceIn(0.75f, rows - 0.25f)
                planNext(n, afterUse = false)
            }
        }
    }

    fun setVisitors(list: List<Visitor>) {
        visitors = list
        val present = npcs.filter { it.visitor != null && it.state != NpcState.GONE && (it.goal != Goal.Leave) }
        for (v in list) if (present.none { it.visitor?.uid == v.uid }) spawn(v.look, v)
        for (n in present) if (list.none { it.uid == n.visitor?.uid }) { n.bubble = null; n.onItemUid = null; walkTo(n, Goal.Leave) }
    }

    /** Makes the first NPC that's using a machine take a tumble (tests and screenshots). */
    fun forceFall(): Boolean {
        val n = npcs.firstOrNull { it.state == NpcState.USING && !it.isVisitor } ?: return false
        fall(n); return true
    }

    fun step(dtMs: Long) {
        var left = dtMs
        while (left > 0) { val d = minOf(50L, left); tick(d); left -= d }
    }

    private fun tick(dt: Long) {
        timeMs += dt
        spawnIn -= dt
        val customers = npcs.count { !it.isVisitor && it.state != NpcState.GONE }
        if (spawnIn <= 0) {
            if (customers < capacity) spawn(randomLook(), null)
            spawnIn = 1500L + rnd.nextLong(2500L)
        }
        for (n in npcs) update(n, dt)
        npcs.removeAll { it.state == NpcState.GONE }
    }

    private fun spawn(look: MascotLook, visitor: Visitor?) {
        val n = Npc(nextId++, look, fat = visitor == null && rnd.nextDouble() < 0.15, visitor = visitor)
        n.x = door.first + 0.5f; n.y = rows + 0.9f
        npcs += n
        n.path.addLast(door.first + 0.5f to door.second + 0.75f)
        planNext(n, afterUse = false, append = true)
    }

    private fun randomLook() = MascotLook(
        skin = rnd.nextInt(5), hair = rnd.nextInt(6), hairStyle = rnd.nextInt(5), shirt = rnd.nextInt(7),
        hat = if (rnd.nextDouble() < 0.15) 1 + rnd.nextInt(3) else 0,
        glasses = if (rnd.nextDouble() < 0.1) 1 + rnd.nextInt(3) else 0,
    )

    // ---- Planning ----

    private fun planNext(n: Npc, afterUse: Boolean, append: Boolean = false) {
        val from = n.path.takeIf { append }?.lastOrNull()?.let { tileOf(it.first, it.second) } ?: tileOf(n.x, n.y)
        val reach = reachable(from)
        fun showcaseGoal() = showcaseGoal(reach)
        fun wanderGoal() = wanderGoal(reach)
        fun useGoal(n: Npc, forVisitor: Boolean) = useGoal(n, forVisitor, reach)
        if (n.isVisitor) {
            // Visitors browse forever: the showcase, a machine to look at, a random spot.
            val g = when (rnd.nextInt(3)) {
                0 -> showcaseGoal() ?: wanderGoal()
                1 -> useGoal(n, forVisitor = true) ?: wanderGoal()
                else -> wanderGoal()
            }
            walkTo(n, g ?: Goal.Leave, append); return
        }
        val roll = rnd.nextDouble()
        val g: Goal? = when {
            afterUse && n.visits >= 3 -> Goal.Leave
            afterUse && roll < 0.30 -> Goal.Leave
            afterUse && roll < 0.55 -> showcaseGoal() ?: useGoal(n, false)
            !afterUse && roll < 0.2 -> showcaseGoal() ?: useGoal(n, false)
            else -> useGoal(n, false) ?: showcaseGoal()
        }
        walkTo(n, g ?: Goal.Leave, append)
    }

    private fun useGoal(n: Npc, forVisitor: Boolean, reach: Set<Pair<Int, Int>>): Goal.Use? {
        val busy = npcs.filter { it !== n }.mapNotNull { (it.goal as? Goal.Use)?.uid ?: it.onItemUid }.toSet()
        val free = gym.items.filter { it.x != null && it.y != null && GymUses.of(it.itemId) != null && (forVisitor || it.uid !in busy) }
            .shuffled(rnd)
        for (item in free) {
            val a = approachTile(item.x!!, item.y!!, Catalog.item(item.itemId).width, reach) ?: continue
            if (!forVisitor && npcs.any { it !== n && (it.goal as? Goal.Use)?.approach == a }) continue
            return Goal.Use(item.uid, a)
        }
        return null
    }

    /** Free tiles in the first row under the wall showcase, if it has anything to look at. */
    private fun showcaseGoal(reach: Set<Pair<Int, Int>>): Goal.Showcase? {
        if (gym.items.none { Catalog.item(it.itemId).isExtreme }) return null
        val (from, to) = showcaseColumns(cols, gym.level)
        val taken = npcs.mapNotNull { (it.goal as? Goal.Showcase)?.tile }.toSet()
        val tiles = (from..to).map { it to 0 }.filter { it in reach && it !in taken }
        return tiles.randomOrNull(rnd)?.let { Goal.Showcase(it) }
    }

    private fun wanderGoal(reach: Set<Pair<Int, Int>>): Goal.Wander? = reach.filter { it != door }.sortedBy { it.second * 100 + it.first }.randomOrNull(rnd)?.let { Goal.Wander(it) }

    /** Free tiles reachable on foot from [from]. */
    private fun reachable(from: Pair<Int, Int>): Set<Pair<Int, Int>> {
        val occ = occupied()
        val seen = linkedSetOf(from); val q = ArrayDeque(listOf(from))
        while (q.isNotEmpty()) {
            val c = q.removeFirst()
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val nx = c.first + dx to c.second + dy
                if (nx.first !in 0 until cols || nx.second !in 0 until rows || nx in seen) continue
                if (nx in occ && nx != door) continue
                seen += nx; q.addLast(nx)
            }
        }
        return seen
    }

    private fun occupied(): Set<Pair<Int, Int>> = buildSet {
        for (it in gym.items) {
            if (it.x == null || it.y == null) continue
            for (dx in 0 until Catalog.item(it.itemId).width) add(it.x + dx to it.y)
        }
    }


    private fun approachTile(x: Int, y: Int, w: Int, reach: Set<Pair<Int, Int>>): Pair<Int, Int>? {
        val c = (0 until w).map { x + it to y + 1 } + listOf(x - 1 to y, x + w to y) + (0 until w).map { x + it to y - 1 }
        return c.firstOrNull { it in reach }
    }

    private fun tileOf(x: Float, y: Float) = Pair(x.toInt().coerceIn(0, cols - 1), (y - 0.25f).toInt().coerceIn(0, rows - 1))

    /** BFS over free tiles (4-neighbour). Returns the tiles after [from], ending at [to]. */
    private fun path(from: Pair<Int, Int>, to: Pair<Int, Int>): List<Pair<Int, Int>>? {
        if (from == to) return emptyList()
        val occ = occupied()
        val prev = HashMap<Pair<Int, Int>, Pair<Int, Int>>()
        val q = ArrayDeque(listOf(from)); val seen = hashSetOf(from)
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            if (cur == to) break
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val nx = cur.first + dx to cur.second + dy
                if (nx.first !in 0 until cols || nx.second !in 0 until rows || nx in seen) continue
                if (nx in occ && nx != to && nx != door) continue
                seen += nx; prev[nx] = cur; q.addLast(nx)
            }
        }
        if (to !in seen) return null
        val out = mutableListOf<Pair<Int, Int>>()
        var c = to
        while (c != from) { out += c; c = prev[c] ?: return null }
        return out.reversed()
    }

    private fun walkTo(n: Npc, g: Goal, append: Boolean = false) {
        n.goal = g
        n.state = NpcState.WALKING
        if (!append) n.path.clear()
        val start = n.path.lastOrNull()?.let { tileOf(it.first, it.second) } ?: tileOf(n.x, n.y)
        val target = when (g) {
            is Goal.Use -> g.approach
            is Goal.Showcase -> g.tile
            is Goal.Wander -> g.tile
            Goal.Leave -> door
        }
        val p = path(start, target)
        if (p == null) {
            // Boxed in (e.g. items placed around it): hop straight to the door.
            n.path.clear(); n.goal = Goal.Leave
            n.path.addLast(door.first + 0.5f to door.second + 0.75f)
            n.path.addLast(door.first + 0.5f to rows + 0.9f)
            return
        }
        for (t in p) n.path.addLast(t.first + 0.5f to t.second + 0.75f)
        if (g == Goal.Leave) n.path.addLast(door.first + 0.5f to rows + 0.9f)
    }

    // ---- Per-tick behaviour ----

    private fun update(n: Npc, dt: Long) {
        n.ageMs += dt
        when (n.state) {
            NpcState.WALKING -> walk(n, dt)
            NpcState.USING -> {
                n.timer -= dt
                if (n.willFallAt >= 0 && n.timer <= n.willFallAt) { fall(n); return }
                if (n.timer <= 0) finishUse(n)
            }
            NpcState.ADMIRING, NpcState.IDLE -> {
                n.timer -= dt
                if (n.timer <= 0) { n.bubble = null; planNext(n, afterUse = true) }
            }
            NpcState.FALLEN -> {
                n.timer -= dt
                if (n.timer <= 0) { n.state = NpcState.RECOVERING; n.timer = 1400; n.activity = Activity.IDLE; n.facing = Facing.FRONT; n.bubble = Bubble.SWEAT }
            }
            NpcState.RECOVERING -> {
                n.timer -= dt
                if (n.timer <= 0) finishUse(n)
            }
            NpcState.GONE -> Unit
        }
    }

    private fun walk(n: Npc, dt: Long) {
        val target = n.path.firstOrNull()
        if (target == null) { arrive(n); return }
        val speed = (if (n.fat) 1.6f else 2.4f) * dt / 1000f
        val dx = target.first - n.x; val dy = target.second - n.y
        val dist = sqrt(dx * dx + dy * dy)
        n.facing = when {
            abs(dx) > abs(dy) -> if (dx > 0) Facing.RIGHT else Facing.LEFT
            dy < 0 -> Facing.BACK
            else -> Facing.FRONT
        }
        n.activity = when (n.facing) {
            Facing.BACK -> Activity.WALK_BACK
            Facing.FRONT -> Activity.WALK_FRONT
            else -> if (n.fat) Activity.WADDLE else Activity.WALK_SIDE
        }
        if (dist <= speed) { n.x = target.first; n.y = target.second; n.path.removeFirst() }
        else { n.x += dx / dist * speed; n.y += dy / dist * speed }
    }

    private fun arrive(n: Npc) {
        when (val g = n.goal) {
            is Goal.Use -> {
                val item = gym.items.firstOrNull { it.uid == g.uid && it.x != null }
                val use = item?.let { GymUses.of(it.itemId) }
                if (item == null || use == null) { planNext(n, afterUse = false); return }
                val w = Catalog.item(item.itemId).width
                n.returnTo = n.x to n.y
                if (n.isVisitor) {
                    // Visitors just check it out.
                    n.state = NpcState.ADMIRING; n.activity = Activity.IDLE; n.facing = Facing.BACK
                    n.bubble = Bubble.THUMBS; n.timer = 3000L + rnd.nextLong(3000L); n.goal = null
                    return
                }
                if (use.onItem) {
                    n.onItemUid = item.uid
                    n.x = item.x!! + w / 2f; n.y = item.y!! + 0.7f
                } else {
                    n.facing = if (n.x < item.x!! + 0.5f) Facing.RIGHT else if (n.x > item.x + w) Facing.LEFT else Facing.FRONT
                }
                n.state = NpcState.USING
                n.activity = use.activity
                n.visits++
                n.timer = 5000L + rnd.nextLong(5000L)
                n.willFallAt = if (canFall(use.activity) && rnd.nextDouble() < fallChance) rnd.nextLong(n.timer / 2) else -1L
                if (use.activity == Activity.DANCE) n.bubble = Bubble.NOTE
            }
            is Goal.Showcase -> {
                n.state = NpcState.ADMIRING; n.activity = Activity.ADMIRE; n.facing = Facing.BACK
                n.bubble = listOf(Bubble.WOW, Bubble.HEART, Bubble.STAR).random(rnd)
                n.timer = 3500L + rnd.nextLong(3000L); n.goal = null
            }
            is Goal.Wander -> { n.state = NpcState.IDLE; n.activity = Activity.IDLE; n.facing = Facing.FRONT; n.timer = 1500L + rnd.nextLong(2000L); n.goal = null }
            Goal.Leave -> n.state = NpcState.GONE
            null -> planNext(n, afterUse = false)
        }
    }

    private fun canFall(a: Activity) = a in setOf(Activity.RUN, Activity.CYCLE, Activity.JUMP, Activity.STRETCH, Activity.PULLUP, Activity.SQUAT, Activity.ROW, Activity.LIFT, Activity.CURL, Activity.PUNCH, Activity.DANCE, Activity.CABLE)

    private fun fall(n: Npc) {
        falls++
        n.state = NpcState.FALLEN; n.activity = Activity.FALL; n.facing = Facing.FRONT
        n.willFallAt = -1L; n.timer = 2600L; n.bubble = null
        // Tumble off the machine onto the floor next to it.
        n.returnTo?.let { n.x = it.first; n.y = it.second }
        n.onItemUid = null
    }

    private fun finishUse(n: Npc) {
        n.bubble = null
        n.returnTo?.let { if (n.onItemUid != null) { n.x = it.first; n.y = it.second } }
        n.onItemUid = null; n.returnTo = null; n.goal = null
        planNext(n, afterUse = true)
    }

    companion object {
        /** The wall showcase spans these floor columns (centered on the back wall). */
        fun showcaseColumns(cols: Int, level: Int): Pair<Int, Int> {
            val slots = Catalog.showcaseSlots(level)
            val widthTiles = (slots * SLOT_PX + 4 + 15) / 16
            val from = ((cols - widthTiles) / 2).coerceAtLeast(0)
            return from to (from + widthTiles - 1).coerceAtMost(cols - 1)
        }

        const val SLOT_PX = 18
    }
}
