package com.couplefitness.app.sync

import android.content.Context
import com.couplefitness.app.domain.RemoteUser
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.*
import java.io.Closeable

/** Reads the fields we need from a google-services.json. */
object FirebaseConfig {
    data class Parsed(val projectId: String, val appId: String, val apiKey: String)

    fun parse(json: String, packageName: String): Parsed {
        val root = try { Json.parseToJsonElement(json.trim()).jsonObject } catch (e: Exception) {
            throw SyncException("Bu geçerli bir google-services.json içeriği değil.")
        }
        val projectId = root["project_info"]?.jsonObject?.get("project_id")?.jsonPrimitive?.contentOrNull
            ?: throw SyncException("project_id bulunamadı.")
        val clients = root["client"]?.jsonArray.orEmpty().map { it.jsonObject }
        val client = clients.firstOrNull {
            it["client_info"]?.jsonObject?.get("android_client_info")?.jsonObject?.get("package_name")?.jsonPrimitive?.contentOrNull == packageName
        } ?: throw SyncException("Firebase'de '$packageName' paket adıyla bir Android uygulaması kayıtlı değil.")
        val appId = client["client_info"]?.jsonObject?.get("mobilesdk_app_id")?.jsonPrimitive?.contentOrNull
            ?: throw SyncException("mobilesdk_app_id bulunamadı.")
        val apiKey = client["api_key"]?.jsonArray?.firstOrNull()?.jsonObject?.get("current_key")?.jsonPrimitive?.contentOrNull
            ?: throw SyncException("api_key bulunamadı.")
        return Parsed(projectId, appId, apiKey)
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
    private val auth: FirebaseAuth
    private val db: FirebaseFirestore

    init {
        val cfg = FirebaseConfig.parse(configJson, context.packageName)
        val name = "fitpals-${cfg.projectId}$instance"
        app = FirebaseApp.getApps(context).firstOrNull { it.name == name } ?: FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder().setProjectId(cfg.projectId).setApplicationId(cfg.appId).setApiKey(cfg.apiKey).build(),
            name,
        )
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
        if (existing != null) {
            val doc = db.collection("codes").document(existing).get().await()
            if (doc.getString("uid") == me) return@wrap existing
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
