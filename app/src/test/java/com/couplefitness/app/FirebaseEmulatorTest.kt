package com.couplefitness.app

import androidx.test.core.app.ApplicationProvider
import com.couplefitness.app.data.Gender
import com.couplefitness.app.data.MainTask
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.RemoteUser
import com.couplefitness.app.sync.FirebaseFriendSync
import com.couplefitness.app.sync.MyPublicData
import com.couplefitness.app.sync.SyncException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * Runs the real Firebase SDK code against the local emulators with the repo's firestore.rules.
 * Start them first:  firebase emulators:start --project demo-fitpals --only auth,firestore
 * then run with FIREBASE_EMULATOR=127.0.0.1. Skipped otherwise.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FirebaseEmulatorTest {
    private val host = System.getenv("FIREBASE_EMULATOR")

    private val config = """
        {"project_info":{"project_number":"1","project_id":"demo-fitpals"},
         "client":[{"client_info":{"mobilesdk_app_id":"1:1:android:abc","android_client_info":{"package_name":"com.couplefitness.app"}},
                    "api_key":[{"current_key":"fake-api-key"}]}]}
    """

    private fun <T> io(block: suspend () -> T): T = runBlocking { withContext(Dispatchers.IO) { block() } }

    private fun waitFor(what: String, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!cond()) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            if (System.currentTimeMillis() > end) fail("timed out waiting for $what")
            Thread.sleep(50)
        }
    }

    @Test fun real_sdk_against_emulator() {
        assumeTrue("FIREBASE_EMULATOR not set", host != null)
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val a = FirebaseFriendSync(ctx, config, host, "-a${System.nanoTime()}")
        val b = FirebaseFriendSync(ctx, config, host, "-b${System.nanoTime()}")

        val uidA = io { a.connect() }
        val uidB = io { b.connect() }
        assertNotEquals(uidA, uidB)

        val codeA = io { a.ensureFriendCode(null) }
        assertEquals(codeA, io { a.ensureFriendCode(codeA) }) // stable
        io { b.ensureFriendCode(null) }

        val today = "2026-12-04"
        io { a.publish(MyPublicData("Gürhan", Gender.MALE, MascotLook(1, 2, 3, 4), mapOf(today to setOf(MainTask.FITNESS)))) }
        io { b.publish(MyPublicData("Yağmur", Gender.FEMALE, MascotLook(), emptyMap())) }

        // A watches its inbox; B adds A by code.
        val incoming = mutableListOf<String>()
        val removed = mutableListOf<String>()
        val pokes = mutableListOf<Pair<String, String>>()
        var visitors: List<com.couplefitness.app.gym.Visitor> = emptyList()
        val inbox = a.observe(
            emptyList(), {}, { add, rem -> incoming += add; removed += rem }, { fail(it) },
            onPoke = { f, e -> pokes += f to e }, onVisitors = { visitors = it },
        )
        val found = io { b.addByCode(codeA.lowercase()) }
        assertEquals(RemoteUser(uidA, "Gürhan", Gender.MALE, MascotLook(1, 2, 3, 4), mapOf(today to setOf(MainTask.FITNESS))), found)
        waitFor("incoming add") { uidB in incoming }

        // B follows A live.
        var latest: List<RemoteUser> = emptyList()
        val watch = b.observe(listOf(uidA), { latest = it }, { _, _ -> }, { fail(it) })
        waitFor("first snapshot") { latest.isNotEmpty() }
        val gym = com.couplefitness.app.data.Gym(1, 2, 0, items = listOf(com.couplefitness.app.data.OwnedItem(0, "bench", 0, 1), com.couplefitness.app.data.OwnedItem(1, "wingsuit")))
        io { a.publish(MyPublicData("Gürhan", Gender.MALE, MascotLook(1, 2, 3, 4, hat = 5), mapOf(today to setOf(MainTask.FITNESS, MainTask.SLEEP)), mapOf(today to setOf(MainTask.SLEEP)), gym)) }
        waitFor("live update") { latest.singleOrNull()?.days?.get(today)?.size == 2 }
        val seen = latest.single()
        assertEquals(setOf(MainTask.SLEEP), seen.verified[today])
        assertEquals(gym, seen.gym)
        assertEquals(5, seen.look.hat)

        // Pokes arrive once and are cleared.
        io { b.poke(uidA, "💪") }
        waitFor("poke") { pokes.isNotEmpty() }
        assertEquals(listOf(uidB to "💪"), pokes)

        // B opens A's gym: A sees B walking around in it, until B leaves.
        io { b.setVisiting(uidA, "Yağmur", MascotLook(hair = 3)) }
        waitFor("visitor") { visitors.singleOrNull()?.uid == uidB }
        assertEquals("Yağmur", visitors.single().name)
        assertEquals(3, visitors.single().look.hair)
        assertTrue(kotlin.math.abs(visitors.single().seenAt - System.currentTimeMillis()) < 60_000)
        io { b.setVisiting(null, "Yağmur", MascotLook()) }
        waitFor("visitor left") { visitors.isEmpty() }

        // Unfriend reaches A's inbox.
        io { b.unfriend(uidA) }
        waitFor("incoming remove") { uidB in removed }

        // Errors are readable.
        val err = runCatching { io { b.addByCode("ZZZZZZ") } }.exceptionOrNull()
        assertTrue(err is SyncException && err.message!!.contains("kimse bulunamadı"))
        watch.close(); inbox.close()
    }
}
