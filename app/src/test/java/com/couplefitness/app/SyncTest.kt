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
    private val listeners = mutableListOf<() -> Unit>()
    var writes = 0
    fun fire() = listeners.toList().forEach { it() }
    fun listen(l: () -> Unit): Closeable { listeners += l; l(); return Closeable { listeners -= l } }
}

class FakeSync(private val b: FakeBackend, private val uid: String, private val rnd: Random) : FriendSync {
    override suspend fun connect() = uid
    override suspend fun ensureFriendCode(existing: String?): String {
        if (existing != null && b.codes[existing] == uid) return existing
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
    ): Closeable = b.listen {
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
}
