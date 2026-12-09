package com.couplefitness.app

import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
import com.couplefitness.app.sync.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.Closeable
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * In-memory stand-in for Firestore with the same semantics the real implementation relies on:
 * a code can only be created once, incoming docs are per-recipient, listeners fire on change.
 */
class FakeBackend {
    val users = mutableMapOf<String, Map<String, Any?>>()
    val codes = mutableMapOf<String, String>()
    val incoming = mutableMapOf<String, MutableMap<String, Boolean>>() // to -> (from -> removed)
    val pokes = mutableMapOf<String, MutableList<Pair<String, String>>>() // to -> [(from, emoji)]
    /** Gym presence: owner uid → (visitor uid → visitor with last heartbeat). */
    val visitors = mutableMapOf<String, MutableMap<String, com.couplefitness.app.gym.Visitor>>()
    var clockMs = 1_000_000L
    /** Google account → uid that owns it. */
    val google = mutableMapOf<String, String>()
    private val listeners = mutableListOf<() -> Unit>()
    var writes = 0
    fun fire() = listeners.toList().forEach { it() }
    fun listen(l: () -> Unit): Closeable { listeners += l; l(); return Closeable { listeners -= l } }
}

class FakeSync(private val b: FakeBackend, private var uid: String, private val rnd: Random) : FriendSync {
    override suspend fun connect() = uid
    override val webClientId = "web-client"
    override suspend fun linkGoogle(idToken: String): GoogleLink {
        val owner = b.google.getOrPut(idToken) { uid }
        uid = owner
        return GoogleLink(owner, "$idToken@gmail.com")
    }
    override suspend fun poke(uid: String, emoji: String) {
        b.pokes.getOrPut(uid) { mutableListOf() } += this.uid to emoji
        b.fire()
    }
    private var visiting: String? = null
    override suspend fun setVisiting(ownerUid: String?, name: String, look: MascotLook) {
        visiting?.let { if (it != ownerUid) b.visitors[it]?.remove(uid) }
        visiting = ownerUid
        if (ownerUid != null) b.visitors.getOrPut(ownerUid) { mutableMapOf() }[uid] = com.couplefitness.app.gym.Visitor(uid, name, look, seenAt = b.clockMs)
        b.fire()
    }
    override suspend fun ensureFriendCode(existing: String?): String {
        if (existing != null && b.codes[existing] == uid) return existing
        b.codes.entries.firstOrNull { it.value == uid }?.let { return it.key } // like reading users/{uid}.code
        while (true) {
            val c = FriendCodes.generate(rnd)
            if (c !in b.codes) { b.codes[c] = uid; return c }
        }
    }
    override suspend fun publish(me: MyPublicData) {
        b.writes++
        b.users[uid] = UserDoc.toMap(me, null)
        b.fire()
    }
    override suspend fun addByCode(code: String): RemoteUser {
        val other = b.codes[FriendCodes.normalize(code)] ?: throw SyncException("'$code' koduyla kimse bulunamadı.")
        if (other == uid) throw SyncException("Bu senin kendi kodun :)")
        b.incoming.getOrPut(other) { mutableMapOf() }[uid] = false
        b.fire()
        return fetch(listOf(other)).single()
    }
    override suspend fun unfriend(uid: String) {
        b.incoming.getOrPut(uid) { mutableMapOf() }[this.uid] = true
        b.fire()
    }
    override suspend fun fetch(uids: List<String>) = uids.mapNotNull { u -> b.users[u]?.let { UserDoc.fromMap(u, it) } }
    override fun observe(
        friendUids: List<String>,
        onFriends: (List<RemoteUser>) -> Unit,
        onIncoming: (List<String>, List<String>) -> Unit,
        onError: (String) -> Unit,
        onPoke: (String, String) -> Unit,
        onVisitors: (List<com.couplefitness.app.gym.Visitor>) -> Unit,
    ): Closeable = b.listen {
        onVisitors(b.visitors[uid]?.values?.toList().orEmpty())
        b.pokes[uid]?.let { list -> val copy = list.toList(); list.clear(); copy.forEach { (f, e) -> onPoke(f, e) } }
        val inbox = b.incoming[uid]
        if (!inbox.isNullOrEmpty()) {
            val copy = inbox.toMap(); inbox.clear()
            onIncoming(copy.filterValues { !it }.keys.toList(), copy.filterValues { it }.keys.toList())
        }
        onFriends(friendUids.mapNotNull { u -> b.users[u]?.let { UserDoc.fromMap(u, it) } })
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncTest {
    private val now = LocalDateTime.of(2026, 12, 4, 21, 0)

    private fun profile(name: String, g: Gender) = calcTargets(g, 30, 175, 70.0, ActivityLevel.MODERATE, Goal.MAINTAIN).let {
        Profile(name, g, 30, 175, 70.0, calorieTarget = it.kcal, proteinTarget = it.protein, carbTarget = it.carbs, fatTarget = it.fat)
    }

    private fun phone(b: FakeBackend, uid: String, name: String, g: Gender) = AppModel(
        null,
        AppState(profile = profile(name, g), sync = SyncSettings(firebaseConfig = "{fake}")),
        clock = { now }, rnd = Random(uid.hashCode()),
        syncFactory = { FakeSync(b, uid, Random(uid.hashCode())) },
    )

    private fun idle(ms: Long = 2000) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    @Test fun two_phones_become_friends_and_see_each_others_ticks() {
        val b = FakeBackend()
        val gurhan = phone(b, "u-gurhan", "Gürhan", Gender.MALE)
        val yagmur = phone(b, "u-yagmur", "Yağmur", Gender.FEMALE)
        idle()
        val gCode = (gurhan.syncStatus.value as SyncStatus.Online).code
        assertTrue(yagmur.syncStatus.value is SyncStatus.Online)

        // Yağmur adds Gürhan by his code → both sides list each other.
        var ok = false
        yagmur.addFriendByCode(gCode.lowercase()) { ok = it }
        idle()
        assertTrue(ok)
        assertEquals(listOf("Gürhan"), yagmur.state.value.friends.map { it.name })
        assertEquals(listOf("Yağmur"), gurhan.state.value.friends.map { it.name })
        assertTrue(gurhan.toasts.value.any { it.contains("Yağmur seni arkadaş olarak ekledi") })

        // Gürhan ticks two tasks → after the publish debounce Yağmur sees them.
        gurhan.toggleMain(MainTask.FITNESS)
        gurhan.toggleMain(MainTask.WATER)
        val writesBefore = b.writes
        idle()
        assertEquals("two quick ticks are batched into one write", writesBefore + 1, b.writes)
        val seen = yagmur.state.value.friends.single()
        assertEquals(setOf(MainTask.FITNESS, MainTask.WATER), friendDone(seen, now.toLocalDate(), now))
        // Not yet 2 tasks for Yağmur herself → no group streak
        assertEquals(0, yagmur.state.value.groupStreak(now.toLocalDate(), now))
        yagmur.toggleMain(MainTask.SLEEP); yagmur.toggleMain(MainTask.SUGAR)
        idle()
        assertEquals(1, yagmur.state.value.groupStreak(now.toLocalDate(), now))
        assertEquals(1, gurhan.state.value.groupStreak(now.toLocalDate(), now))

        // Mascot customisation syncs too.
        gurhan.saveProfile(gurhan.state.value.profile!!.copy(look = MascotLook(4, 3, 2, 5)))
        idle()
        assertEquals(MascotLook(4, 3, 2, 5), yagmur.state.value.friends.single().look)

        // Unfriend propagates.
        gurhan.removeFriend(gurhan.state.value.friends.single().id)
        idle()
        assertTrue(gurhan.state.value.friends.isEmpty())
        assertTrue(yagmur.state.value.friends.isEmpty())
    }

    @Test fun bad_codes_are_reported() {
        val b = FakeBackend()
        val a = phone(b, "u-a", "Ali", Gender.MALE)
        idle()
        var result: Boolean? = null
        a.addFriendByCode("ZZZZZZ") { result = it }
        idle()
        assertEquals(false, result)
        assertTrue(a.toasts.value.any { it.contains("kimse bulunamadı") })
        a.addFriendByCode((a.syncStatus.value as SyncStatus.Online).code) { result = it }
        idle()
        assertTrue(a.toasts.value.any { it.contains("kendi kodun") })
        assertTrue(a.state.value.friends.isEmpty())
    }

    @Test fun friend_code_is_kept_across_restarts() {
        val b = FakeBackend()
        val a = phone(b, "u-a", "Ali", Gender.MALE)
        idle()
        val code = (a.syncStatus.value as SyncStatus.Online).code
        val again = AppModel(null, a.state.value, clock = { now }, syncFactory = { FakeSync(b, "u-a", Random(9)) })
        idle()
        assertEquals(SyncStatus.Online(code), again.syncStatus.value)
        assertEquals(1, b.codes.size)
    }

    @Test fun user_doc_round_trip_and_config_parsing() {
        val me = MyPublicData("Ece", Gender.FEMALE, MascotLook(1, 2, 3, 4), mapOf("2026-12-04" to setOf(MainTask.SLEEP, MainTask.WATER)))
        val back = UserDoc.fromMap("x", UserDoc.toMap(me, "ABC123"))!!
        assertEquals(RemoteUser("x", "Ece", Gender.FEMALE, MascotLook(1, 2, 3, 4), me.days), back)
        assertNull(UserDoc.fromMap("x", mapOf("gender" to "MALE")))

        val json = """
            {"project_info":{"project_number":"1","project_id":"fit-pals-123","storage_bucket":"x"},
             "client":[
               {"client_info":{"mobilesdk_app_id":"1:1:android:other","android_client_info":{"package_name":"com.other"}},"api_key":[{"current_key":"K0"}]},
               {"client_info":{"mobilesdk_app_id":"1:1:android:abc","android_client_info":{"package_name":"com.couplefitness.app"}},"api_key":[{"current_key":"AIzaTEST"}]}
             ]}
        """
        assertEquals(FirebaseConfig.Parsed("fit-pals-123", "1:1:android:abc", "AIzaTEST"), FirebaseConfig.parse(json, "com.couplefitness.app"))
        val err = runCatching { FirebaseConfig.parse(json, "com.wrong") }.exceptionOrNull()
        assertTrue(err is SyncException && err.message!!.contains("paket adıyla"))
        assertTrue(runCatching { FirebaseConfig.parse("not json", "p") }.exceptionOrNull() is SyncException)
    }

    @Test fun pokes_gyms_and_verified_ticks_reach_friends() {
        val b = FakeBackend()
        val gurhan = phone(b, "u-gurhan", "Gürhan", Gender.MALE)
        val yagmur = phone(b, "u-yagmur", "Yağmur", Gender.FEMALE)
        idle()
        yagmur.addFriendByCode((gurhan.syncStatus.value as SyncStatus.Online).code)
        idle()

        // Poke: arrives as a message + a bubble over the sender's mascot.
        val fOnG = gurhan.state.value.friends.single()
        yagmur.poke(yagmur.state.value.friends.single().id, "👉")
        idle(500)
        assertTrue(gurhan.toasts.value.any { it.contains("Yağmur seni dürttü") })
        assertEquals("👉", gurhan.bubbles.value[fOnG.id])
        idle(9000)
        assertNull("bubble fades", gurhan.bubbles.value[fOnG.id])

        // Health-verified tasks and the gym are visible to friends.
        val today = now.toLocalDate()
        // Gürhan's phone, now with Health Connect data:
        val m = AppModel(null, gurhan.state.value, clock = { now }, syncFactory = { FakeSync(b, "u-gurhan", Random(1)) },
            health = object : com.couplefitness.app.health.HealthSource {
                override fun available() = true
                override suspend fun hasPermissions() = true
                override suspend fun read(date: java.time.LocalDate) = if (date == today) HealthDay(480, 45, 9000, 2600) else HealthDay()
            })
        idle()
        m.setHealthConnect(true)
        idle()
        assertEquals(setOf(MainTask.SLEEP, MainTask.FITNESS, MainTask.WATER), m.state.value.day(today).verified)
        m.buyItem("dumbbell")
        idle()
        val seen = yagmur.state.value.friends.single()
        assertEquals(setOf(MainTask.SLEEP, MainTask.FITNESS, MainTask.WATER), friendVerified(seen, today))
        assertEquals(listOf("dumbbell"), friendGym(seen)!!.items.map { it.itemId })
    }

    @Test fun google_link_keeps_account_and_code_after_reinstall() {
        val b = FakeBackend()
        val a = phone(b, "u-anon1", "Ali", Gender.MALE)
        idle()
        val code = (a.syncStatus.value as SyncStatus.Online).code
        a.linkGoogle("ali")
        idle()
        assertEquals("ali@gmail.com", a.state.value.sync.googleEmail)
        assertEquals("u-anon1", a.state.value.sync.uid)

        // Reinstall: new anonymous uid and empty local state, then sign in with the same Google account.
        val fresh = phone(b, "u-anon2", "Ali", Gender.MALE)
        idle()
        assertNotEquals(code, (fresh.syncStatus.value as SyncStatus.Online).code)
        fresh.linkGoogle("ali")
        idle()
        assertEquals("u-anon1", fresh.state.value.sync.uid)
        assertEquals(SyncStatus.Online(code), fresh.syncStatus.value)
    }

    @Test fun live_visitors_show_up_in_my_gym_and_leave() {
        val b = FakeBackend()
        val gurhan = phone(b, "u-gurhan", "Gürhan", Gender.MALE).also { it.nowMs = { b.clockMs } }
        val yagmur = phone(b, "u-yagmur", "Yağmur", Gender.FEMALE).also { it.nowMs = { b.clockMs } }
        idle()
        yagmur.addFriendByCode((gurhan.syncStatus.value as SyncStatus.Online).code)
        idle()
        assertTrue(gurhan.myGymVisitors.value.isEmpty())

        // Yağmur opens Gürhan's gym: he sees her walking around in it.
        val gOnY = yagmur.state.value.friends.single()
        yagmur.visitFriendGym(gOnY)
        idle(500)
        val v = gurhan.myGymVisitors.value.single()
        assertEquals("u-yagmur", v.uid)
        assertEquals("Yağmur", v.name)
        assertEquals(yagmur.state.value.profile!!.look, v.look)

        // Heartbeats keep her there past the freshness window...
        b.clockMs += VISITOR_TTL_MS - 1000
        idle(VISITOR_HEARTBEAT_MS)
        b.clockMs += VISITOR_TTL_MS - 1000
        gurhan.gymOpened(true)
        idle(5500)
        assertEquals(1, gurhan.myGymVisitors.value.count { it.uid == "u-yagmur" })

        // ...and closing the gym removes her.
        yagmur.visitFriendGym(null)
        idle(500)
        assertTrue(gurhan.myGymVisitors.value.none { it.uid == "u-yagmur" })

        // A visitor whose app died (no heartbeat) disappears after the window.
        b.visitors.getOrPut("u-gurhan") { mutableMapOf() }["u-ghost"] =
            com.couplefitness.app.gym.Visitor("u-ghost", "Hayalet", MascotLook(), seenAt = b.clockMs)
        b.fire()
        assertEquals(1, gurhan.myGymVisitors.value.count { it.uid == "u-ghost" })
        b.clockMs += VISITOR_TTL_MS + 1
        idle(5500)
        assertTrue(gurhan.myGymVisitors.value.none { it.uid == "u-ghost" })
        gurhan.gymOpened(false)
    }
}
