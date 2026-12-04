package com.couplefitness.app.sync

import com.couplefitness.app.data.Gender
import com.couplefitness.app.data.MainTask
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.domain.RemoteUser
import java.io.Closeable

/** What I publish about myself. */
data class MyPublicData(
    val name: String,
    val gender: Gender,
    val look: MascotLook,
    val days: Map<String, Set<MainTask>>,
)

class SyncException(msg: String) : Exception(msg)

/**
 * Cloud friend sync. Each user publishes their name, mascot and recent ticks;
 * friends are linked by a short friend code, both ways.
 */
interface FriendSync {
    /** Signs in (anonymously) and returns my uid. */
    suspend fun connect(): String

    /** Returns my friend code, creating one the first time. */
    suspend fun ensureFriendCode(existing: String?): String

    suspend fun publish(me: MyPublicData)

    /** Looks up [code], tells that user I added them, and returns them. */
    suspend fun addByCode(code: String): RemoteUser

    /** Removes the link both ways where possible. */
    suspend fun unfriend(uid: String)

    /**
     * Streams my friends' data, plus link changes made by others:
     * [onIncoming] gets uids of users who added me and uids of users who removed me.
     */
    fun observe(
        friendUids: List<String>,
        onFriends: (List<RemoteUser>) -> Unit,
        onIncoming: (added: List<String>, removed: List<String>) -> Unit,
        onError: (String) -> Unit,
    ): Closeable

    /** Fetches users by uid (used for incoming adds). */
    suspend fun fetch(uids: List<String>): List<RemoteUser>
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
        "look" to mapOf("skin" to me.look.skin, "hair" to me.look.hair, "hairStyle" to me.look.hairStyle, "shirt" to me.look.shirt),
        "code" to code,
        "days" to me.days.mapValues { (_, v) -> v.map { it.name }.sorted() },
    )

    @Suppress("UNCHECKED_CAST")
    fun fromMap(uid: String, m: Map<String, Any?>): RemoteUser? {
        val name = m["name"] as? String ?: return null
        val gender = runCatching { Gender.valueOf(m["gender"] as String) }.getOrDefault(Gender.MALE)
        val l = m["look"] as? Map<String, Any?> ?: emptyMap()
        fun n(k: String) = (l[k] as? Number)?.toInt() ?: 0
        val days = (m["days"] as? Map<String, Any?>).orEmpty().mapValues { (_, v) ->
            (v as? List<*>).orEmpty().mapNotNull { t -> runCatching { MainTask.valueOf(t as String) }.getOrNull() }.toSet()
        }
        return RemoteUser(uid, name.take(16), gender, MascotLook(n("skin"), n("hair"), n("hairStyle"), n("shirt")), days)
    }
}
