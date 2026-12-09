package com.couplefitness.app.sync

import com.couplefitness.app.data.Gender
import com.couplefitness.app.data.Gym
import com.couplefitness.app.data.MainTask
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.data.OwnedItem
import com.couplefitness.app.domain.RemoteUser
import com.couplefitness.app.gym.Visitor
import java.io.Closeable

/** What I publish about myself. */
data class MyPublicData(
    val name: String,
    val gender: Gender,
    val look: MascotLook,
    val days: Map<String, Set<MainTask>>,
    val verified: Map<String, Set<MainTask>> = emptyMap(),
    val gym: Gym? = null,
)

data class GoogleLink(val uid: String, val email: String)

class SyncException(msg: String) : Exception(msg)

/**
 * Cloud friend sync. Each user publishes their name, mascot, recent ticks and gym;
 * friends are linked by a short friend code, both ways.
 */
interface FriendSync {
    /** Signs in (anonymously, or with the Google account linked earlier) and returns my uid. */
    suspend fun connect(): String

    /** Returns my friend code, creating one the first time. */
    suspend fun ensureFriendCode(existing: String?): String

    suspend fun publish(me: MyPublicData)

    /** Looks up [code], tells that user I added them, and returns them. */
    suspend fun addByCode(code: String): RemoteUser

    /** Removes the link both ways where possible. */
    suspend fun unfriend(uid: String)

    /** Sends a friend an emoji reaction ("dürt"). */
    suspend fun poke(uid: String, emoji: String)

    /**
     * Streams my friends' data, plus things others did to me:
     * [onIncoming] gets uids of users who added me and uids of users who removed me,
     * [onPoke] gets (sender uid, emoji).
     */
    fun observe(
        friendUids: List<String>,
        onFriends: (List<RemoteUser>) -> Unit,
        onIncoming: (added: List<String>, removed: List<String>) -> Unit,
        onError: (String) -> Unit,
        onPoke: (from: String, emoji: String) -> Unit = { _, _ -> },
        onVisitors: (List<Visitor>) -> Unit = {},
    ): Closeable

    /**
     * Live presence: marks me as looking at [ownerUid]'s gym right now (call again every ~30 s as a heartbeat),
     * or, with null, leaves the gym I was in. The owner sees me walking around their gym.
     */
    suspend fun setVisiting(ownerUid: String?, name: String, look: MascotLook) {}

    /** Fetches users by uid (used for incoming adds). */
    suspend fun fetch(uids: List<String>): List<RemoteUser>

    /** OAuth web client id for "Sign in with Google"; null if Google sign-in is not enabled in the project. */
    val webClientId: String? get() = null

    /**
     * Links the current (anonymous) account to a Google account. If that Google account already has
     * a Fit Pals account (e.g. after reinstalling), signs in to it instead: the returned uid then differs.
     */
    suspend fun linkGoogle(idToken: String): GoogleLink = throw SyncException("Google girişi desteklenmiyor")
}

object FriendCodes {
    // No 0/O/1/I to avoid typos when reading a code aloud.
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun generate(rnd: kotlin.random.Random = kotlin.random.Random.Default): String =
        (1..6).map { ALPHABET[rnd.nextInt(ALPHABET.length)] }.joinToString("")
    fun normalize(input: String): String = input.uppercase().filter { it.isLetterOrDigit() }
}

/** Maps between [RemoteUser] fields and Firestore document maps. Kept pure for tests. */
object UserDoc {
    fun toMap(me: MyPublicData, code: String?): Map<String, Any?> = mapOf(
        "name" to me.name,
        "gender" to me.gender.name,
        "look" to lookToMap(me.look),
        "code" to code,
        "days" to tasksMap(me.days),
        "verified" to tasksMap(me.verified),
        "gym" to me.gym?.let(::gymToMap),
    )

    private fun tasksMap(m: Map<String, Set<MainTask>>) = m.mapValues { (_, v) -> v.map { it.name }.sorted() }

    /** Firestore has no nested arrays, so items are "id,x,y" strings (just "id" when not placed). */
    fun gymToMap(g: Gym): Map<String, Any> = mapOf(
        "level" to g.level, "wall" to g.wallColor, "floor" to g.floorColor,
        "items" to g.items.map { if (it.x != null && it.y != null) "${it.itemId},${it.x},${it.y}" else it.itemId }.take(80),
    )

    @Suppress("UNCHECKED_CAST")
    fun gymFromMap(m: Map<String, Any?>?): Gym? {
        m ?: return null
        fun n(k: String) = (m[k] as? Number)?.toInt() ?: 0
        val items = (m["items"] as? List<*>).orEmpty().mapIndexedNotNull { i, raw ->
            val parts = (raw as? String)?.split(',') ?: return@mapIndexedNotNull null
            val id = parts[0]
            if (runCatching { com.couplefitness.app.domain.Catalog.item(id) }.isFailure) return@mapIndexedNotNull null
            OwnedItem(i.toLong(), id, parts.getOrNull(1)?.toIntOrNull(), parts.getOrNull(2)?.toIntOrNull())
        }
        return Gym(n("level").coerceIn(0, 3), n("wall"), n("floor"), items = items)
    }

    @Suppress("UNCHECKED_CAST")
    private fun tasksFrom(v: Any?): Map<String, Set<MainTask>> = (v as? Map<String, Any?>).orEmpty().mapValues { (_, list) ->
        (list as? List<*>).orEmpty().mapNotNull { t -> runCatching { MainTask.valueOf(t as String) }.getOrNull() }.toSet()
    }

    fun lookToMap(l: MascotLook) = mapOf(
        "skin" to l.skin, "hair" to l.hair, "hairStyle" to l.hairStyle, "shirt" to l.shirt, "hat" to l.hat, "glasses" to l.glasses,
    )

    @Suppress("UNCHECKED_CAST")
    fun lookFromMap(m: Any?): MascotLook {
        val l = m as? Map<String, Any?> ?: emptyMap()
        fun n(k: String) = (l[k] as? Number)?.toInt() ?: 0
        return MascotLook(n("skin"), n("hair"), n("hairStyle"), n("shirt"), n("hat"), n("glasses"))
    }

    /** A visitor presence document (users/{owner}/visitors/{visitor}). */
    fun visitorFromMap(uid: String, m: Map<String, Any?>, seenAt: Long): Visitor? {
        val name = m["name"] as? String ?: return null
        return Visitor(uid, name.take(16), lookFromMap(m["look"]), seenAt = seenAt)
    }

    @Suppress("UNCHECKED_CAST")
    fun fromMap(uid: String, m: Map<String, Any?>): RemoteUser? {
        val name = m["name"] as? String ?: return null
        val gender = runCatching { Gender.valueOf(m["gender"] as String) }.getOrDefault(Gender.MALE)
        return RemoteUser(
            uid, name.take(16), gender, lookFromMap(m["look"]),
            tasksFrom(m["days"]), tasksFrom(m["verified"]), gymFromMap(m["gym"] as? Map<String, Any?>),
        )
    }
}
