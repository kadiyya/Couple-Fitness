package com.couplefitness.app.sync

import android.content.Context
import com.couplefitness.app.domain.RemoteUser
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.couplefitness.app.data.MascotLook
import com.couplefitness.app.gym.Visitor
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.*
import java.io.Closeable

/** Reads the fields we need from a google-services.json. */
object FirebaseConfig {
    /** [webClientId] is the OAuth "web" client Firebase creates once Google sign-in is enabled. */
    data class Parsed(val projectId: String, val appId: String, val apiKey: String, val webClientId: String? = null)

    fun parse(json: String, packageName: String): Parsed {
        val root = try { Json.parseToJsonElement(json.trim()).jsonObject } catch (e: Exception) {
            throw SyncException("Bu geçerli bir google-services.json içeriği değil.")
        }
        val projectId = root["project_info"]?.jsonObject?.get("project_id")?.jsonPrimitive?.contentOrNull
            ?: throw SyncException("project_id bulunamadı.")
        val clients = root["client"]?.jsonArray.orEmpty().map { it.jsonObject }
        fun pkg(c: kotlinx.serialization.json.JsonObject) =
            c["client_info"]?.jsonObject?.get("android_client_info")?.jsonObject?.get("package_name")?.jsonPrimitive?.contentOrNull
        // The sandbox build (….sandbox) can share the main app's registration.
        val client = clients.firstOrNull { pkg(it) == packageName }
            ?: clients.firstOrNull { pkg(it) == packageName.removeSuffix(".sandbox") }
            ?: throw SyncException("Firebase'de '$packageName' paket adıyla bir Android uygulaması kayıtlı değil.")
        val appId = client["client_info"]?.jsonObject?.get("mobilesdk_app_id")?.jsonPrimitive?.contentOrNull
            ?: throw SyncException("mobilesdk_app_id bulunamadı.")
        val apiKey = client["api_key"]?.jsonArray?.firstOrNull()?.jsonObject?.get("current_key")?.jsonPrimitive?.contentOrNull
            ?: throw SyncException("api_key bulunamadı.")
        val webClient = client["oauth_client"]?.jsonArray.orEmpty().map { it.jsonObject }
            .firstOrNull { it["client_type"]?.jsonPrimitive?.intOrNull == 3 }
            ?.get("client_id")?.jsonPrimitive?.contentOrNull
        return Parsed(projectId, appId, apiKey, webClient)
    }
}

/** One named FirebaseApp per project, shared by friend sync and the Gemini meal assistant. */
object FirebaseApps {
    fun get(context: Context, configJson: String, instance: String = ""): FirebaseApp {
        val cfg = FirebaseConfig.parse(configJson, context.packageName)
        val name = "fitpals-${cfg.projectId}$instance"
        return FirebaseApp.getApps(context).firstOrNull { it.name == name } ?: FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder().setProjectId(cfg.projectId).setApplicationId(cfg.appId).setApiKey(cfg.apiKey).build(),
            name,
        )
    }
}

/**
 * Firestore layout (fits the free Spark plan; no Cloud Functions needed):
 *  users/{uid}                 name, gender, look, code, days{date:[tasks]}, updatedAt
 *  users/{uid}/incoming/{from} someone added (or removed) me: {removed: bool}
 *  codes/{CODE}                {uid}
 * Security rules: see firestore.rules in the repository.
 */
class FirebaseFriendSync(
    context: Context,
    configJson: String,
    /** For tests: talk to the local Firebase emulators on this host. */
    emulatorHost: String? = null,
    /** For tests: separate app instance (= separate signed-in user). */
    instance: String = "",
) : FriendSync {
    private val app: FirebaseApp
    override val webClientId: String?
    private val auth: FirebaseAuth
    private val db: FirebaseFirestore

    init {
        val cfg = FirebaseConfig.parse(configJson, context.packageName)
        webClientId = cfg.webClientId
        app = FirebaseApps.get(context, configJson, instance)
        auth = FirebaseAuth.getInstance(app)
        db = FirebaseFirestore.getInstance(app)
        if (emulatorHost != null) {
            runCatching { auth.useEmulator(emulatorHost, 9099) }
            runCatching { db.useEmulator(emulatorHost, 8080) }
        }
    }

    private val me: String get() = auth.currentUser?.uid ?: throw SyncException("Önce bağlan.")

    override suspend fun connect(): String = wrap("Giriş yapılamadı") {
        auth.currentUser?.uid ?: auth.signInAnonymously().await().user!!.uid
    }

    override suspend fun ensureFriendCode(existing: String?): String = wrap("Arkadaş kodu alınamadı") {
        // After a reinstall + Google sign-in the code is only known from my user doc.
        val candidate = existing ?: db.collection("users").document(me).get().await().getString("code")
        if (candidate != null) {
            val doc = db.collection("codes").document(candidate).get().await()
            if (doc.getString("uid") == me) return@wrap candidate
        }
        repeat(8) {
            val code = FriendCodes.generate()
            // Rules only allow *creating* a code doc, so a taken code fails instead of being stolen.
            val ok = runCatching { db.collection("codes").document(code).set(mapOf("uid" to me)).await() }.isSuccess
            if (ok) {
                db.collection("users").document(me).set(mapOf("code" to code), SetOptions.merge()).await()
                return@wrap code
            }
        }
        throw SyncException("Kod üretilemedi, tekrar dene.")
    }

    override suspend fun publish(me: MyPublicData) = wrap("Veriler gönderilemedi") {
        val data = UserDoc.toMap(me, null).filterKeys { it != "code" } + ("updatedAt" to FieldValue.serverTimestamp())
        // "days" is replaced as a whole so old days drop out.
        db.collection("users").document(this.me).set(data, SetOptions.merge()).await()
        Unit
    }

    override suspend fun addByCode(code: String): RemoteUser = wrap("Arkadaş eklenemedi") {
        val c = FriendCodes.normalize(code)
        val uid = db.collection("codes").document(c).get().await().getString("uid")
            ?: throw SyncException("'$c' koduyla kimse bulunamadı.")
        if (uid == me) throw SyncException("Bu senin kendi kodun :)")
        db.collection("users").document(uid).collection("incoming").document(me)
            .set(mapOf("removed" to false, "at" to FieldValue.serverTimestamp())).await()
        fetch(listOf(uid)).firstOrNull() ?: throw SyncException("Arkadaşın henüz profilini yüklememiş.")
    }

    override suspend fun unfriend(uid: String) = wrap("Arkadaş silinemedi") {
        db.collection("users").document(uid).collection("incoming").document(me)
            .set(mapOf("removed" to true, "at" to FieldValue.serverTimestamp())).await()
        Unit
    }

    override suspend fun poke(uid: String, emoji: String) = wrap("Gönderilemedi") {
        db.collection("users").document(uid).collection("pokes")
            .add(mapOf("from" to me, "emoji" to emoji, "at" to FieldValue.serverTimestamp())).await()
        Unit
    }

    private var visiting: String? = null

    override suspend fun setVisiting(ownerUid: String?, name: String, look: MascotLook) = wrap("Ziyaret bildirilemedi") {
        val prev = visiting
        if (prev != null && prev != ownerUid) {
            runCatching { db.collection("users").document(prev).collection("visitors").document(me).delete().await() }
        }
        visiting = ownerUid
        if (ownerUid != null) {
            db.collection("users").document(ownerUid).collection("visitors").document(me)
                .set(mapOf("name" to name.take(40), "look" to UserDoc.lookToMap(look), "at" to FieldValue.serverTimestamp())).await()
        }
        Unit
    }

    override suspend fun linkGoogle(idToken: String): GoogleLink = wrap("Google ile bağlanılamadı") {
        val cred = GoogleAuthProvider.getCredential(idToken, null)
        val user = auth.currentUser
        val result = try {
            if (user != null && user.isAnonymous) user.linkWithCredential(cred).await() else auth.signInWithCredential(cred).await()
        } catch (e: FirebaseAuthUserCollisionException) {
            // This Google account already owns a Fit Pals account: switch to it.
            auth.signInWithCredential(cred).await()
        }
        val u = result.user ?: throw SyncException("Google hesabı okunamadı")
        GoogleLink(u.uid, u.email.orEmpty())
    }

    override suspend fun fetch(uids: List<String>): List<RemoteUser> = wrap("Arkadaşlar okunamadı") {
        uids.distinct().chunked(30).flatMap { chunk ->
            db.collection("users").whereIn(FieldPath.documentId(), chunk).get().await().documents
                .mapNotNull { d -> d.data?.let { UserDoc.fromMap(d.id, it) } }
        }
    }

    override fun observe(
        friendUids: List<String>,
        onFriends: (List<RemoteUser>) -> Unit,
        onIncoming: (added: List<String>, removed: List<String>) -> Unit,
        onError: (String) -> Unit,
        onPoke: (from: String, emoji: String) -> Unit,
        onVisitors: (List<Visitor>) -> Unit,
    ): Closeable {
        val regs = mutableListOf<ListenerRegistration>()
        val uid = me
        friendUids.distinct().chunked(30).forEach { chunk ->
            regs += db.collection("users").whereIn(FieldPath.documentId(), chunk).addSnapshotListener { snap, err ->
                if (err != null) { onError("Senkron hatası: ${err.message}"); return@addSnapshotListener }
                onFriends(snap!!.documents.mapNotNull { d -> d.data?.let { UserDoc.fromMap(d.id, it) } })
            }
        }
        regs += db.collection("users").document(uid).collection("incoming").addSnapshotListener { snap, err ->
            if (err != null) { onError("Senkron hatası: ${err.message}"); return@addSnapshotListener }
            val docs = snap!!.documents
            if (docs.isEmpty()) return@addSnapshotListener
            onIncoming(docs.filter { it.getBoolean("removed") != true }.map { it.id }, docs.filter { it.getBoolean("removed") == true }.map { it.id })
            docs.forEach { it.reference.delete() } // processed
        }
        regs += db.collection("users").document(uid).collection("pokes").addSnapshotListener { snap, err ->
            if (err != null) { onError("Senkron hatası: ${err.message}"); return@addSnapshotListener }
            snap!!.documents.forEach { d ->
                val from = d.getString("from"); val emoji = d.getString("emoji")
                if (from != null && emoji != null) onPoke(from, emoji)
                d.reference.delete()
            }
        }
        regs += db.collection("users").document(uid).collection("visitors").addSnapshotListener { snap, err ->
            if (err != null) { onError("Senkron hatası: ${err.message}"); return@addSnapshotListener }
            val now = System.currentTimeMillis()
            onVisitors(snap!!.documents.mapNotNull { d ->
                val at = d.getTimestamp("at")?.toDate()?.time ?: now
                // Clean up presence left behind by visitors whose app was killed.
                if (now - at > 10 * 60_000L) { d.reference.delete(); return@mapNotNull null }
                d.data?.let { UserDoc.visitorFromMap(d.id, it, at) }
            })
        }
        return Closeable { regs.forEach { it.remove() } }
    }

    private suspend fun <T> wrap(what: String, block: suspend () -> T): T = try {
        block()
    } catch (e: SyncException) {
        throw e
    } catch (e: Exception) {
        throw SyncException("$what: ${e.message}")
    }
}
