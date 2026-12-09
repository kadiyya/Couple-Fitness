package com.couplefitness.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefitness.app.ai.AiException
import com.couplefitness.app.ai.AiReply
import com.couplefitness.app.ai.ChatMsg
import com.couplefitness.app.ai.MealAi
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
import com.couplefitness.app.health.HealthSource
import com.couplefitness.app.gym.Visitor
import com.couplefitness.app.sync.FriendSync
import com.couplefitness.app.sync.MyPublicData
import com.couplefitness.app.sync.SyncException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.Closeable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

data class MealChat(
    val messages: List<ChatMsg> = emptyList(),
    val loading: Boolean = false,
    val result: AiReply.Result? = null,
    val error: String? = null,
)

sealed interface SyncStatus {
    data object Off : SyncStatus
    data object Connecting : SyncStatus
    data class Online(val code: String) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

const val VISITOR_TTL_MS = 90_000L
const val VISITOR_HEARTBEAT_MS = 30_000L

class AppModel(
    private val store: Store?,
    initial: AppState? = null,
    val clock: () -> LocalDateTime = { LocalDateTime.now() },
    private val rnd: Random = Random.Default,
    /** Builds the meal assistant from the AI settings and the active Firebase config. */
    private val aiFactory: (AiSettings, String) -> MealAi = { s, _ -> MealAi.from(s) },
    /** Builds the cloud sync from a google-services.json; null = sync unavailable (tests/previews). */
    private val syncFactory: ((String) -> FriendSync)? = null,
    /** google-services.json compiled into the app (app/google-services.json at build time), if any. */
    val builtInFirebaseConfig: String = "",
    private val health: HealthSource? = null,
    /** Posts a system notification (title, text) when the app is in the background. */
    private val notifier: ((String, String) -> Unit)? = null,
    /** Sandbox edition: everything unlocked, lots of points. */
    val sandbox: Boolean = false,
) : ViewModel() {

    private val _state = MutableStateFlow(initial ?: store?.load() ?: AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    /** Short messages ("+100 puan", "Bronz Sandık kazandın") for a snackbar. */
    private val _toasts = MutableStateFlow<List<String>>(emptyList())
    val toasts: StateFlow<List<String>> = _toasts.asStateFlow()

    private val _chat = MutableStateFlow(MealChat())
    val chat: StateFlow<MealChat> = _chat.asStateFlow()

    val today: LocalDate get() = clock().toLocalDate()

    private val _sync = MutableStateFlow<SyncStatus>(SyncStatus.Off)
    val syncStatus: StateFlow<SyncStatus> = _sync.asStateFlow()
    private var sync: FriendSync? = null
    private var observer: Closeable? = null
    private var observedUids: List<String> = emptyList()
    private var publishJob: Job? = null

    /** Set by the activity: system notifications only while the app is not visible. */
    var inForeground = true

    /** Emoji bubbles shown over friends' mascots for a few seconds: friend id → emoji. */
    private val _bubbles = MutableStateFlow<Map<Long, String>>(emptyMap())
    val bubbles: StateFlow<Map<Long, String>> = _bubbles.asStateFlow()

    /** Last Health Connect reading, for the profile screen. */
    private val _lastHealth = MutableStateFlow<HealthDay?>(null)
    val lastHealth: StateFlow<HealthDay?> = _lastHealth.asStateFlow()

    /** Real players looking at my gym (from the cloud) and demo friends dropping by. */
    private val remoteVisitors = MutableStateFlow<List<Visitor>>(emptyList())
    private val demoVisitors = MutableStateFlow<List<Visitor>>(emptyList())
    private val _visitors = MutableStateFlow<List<Visitor>>(emptyList())
    val myGymVisitors: StateFlow<List<Visitor>> = _visitors.asStateFlow()
    private var gymJob: Job? = null
    private var visitJob: Job? = null

    /** Wall-clock time for presence freshness (overridable in tests). */
    var nowMs: () -> Long = { System.currentTimeMillis() }

    /** The Firebase config in use: pasted by the user, else the one built into the app. */
    val firebaseConfig: String get() = _state.value.sync.firebaseConfig.ifBlank { builtInFirebaseConfig }

    init {
        // Old installs defaulted to Claude; without a key, switch them to the key-less Google option.
        _state.value.ai.let { if (it.provider != AiProvider.GOOGLE && it.claudeKey.isBlank() && it.geminiKey.isBlank()) _state.value = _state.value.copy(ai = it.copy(provider = AiProvider.GOOGLE)) }
        settle()
        applySandbox()
        if (firebaseConfig.isNotBlank()) startSync()
    }

    /** Pays out bonuses for days that have ended. Call on start and when the app resumes. */
    fun settle() = apply { Game.settlePastDays(_state.value, today) }

    private fun commit(next: AppState) {
        val old = _state.value
        val badges = Badges.check(next, clock())
        val s = badges.state
        _state.value = s
        store?.save(s)
        if (badges.events.isNotEmpty()) _toasts.update { it + badges.events }
        if (sync != null && (old.days != s.days || old.profile != s.profile || old.gym != s.gym)) schedulePublish()
        if (sync != null && remoteUids(old) != remoteUids(s)) restartObserver()
    }

    /** Friend news: a snackbar in the app, a notification when it is in the background. */
    private fun alert(msg: String) {
        if (inForeground || notifier == null) toast(msg)
        else if (_state.value.notifications.friendAlerts) notifier.invoke("Fit Pals", msg)
    }

    // ---- Cloud friend sync ----

    private fun remoteUids(s: AppState) = s.friends.mapNotNull { it.remoteUid }.sorted()

    private fun toast(msg: String) = _toasts.update { it + msg }

    fun setFirebaseConfig(json: String) {
        stopSync()
        commit(_state.value.copy(sync = _state.value.sync.copy(firebaseConfig = json.trim())))
        if (json.isNotBlank()) startSync() else _sync.value = SyncStatus.Off
    }

    fun startSync() {
        val factory = syncFactory ?: return
        val cfg = firebaseConfig
        if (cfg.isBlank() || _state.value.profile == null) return
        try { connectWith(factory(cfg)) } catch (e: Exception) { _sync.value = SyncStatus.Failed(e.message ?: "Firebase hatası") }
    }

    /** Signs in with [sy], gets the friend code, publishes and starts listening. */
    private fun connectWith(sy: FriendSync) {
        _sync.value = SyncStatus.Connecting
        viewModelScope.launch {
            try {
                val uid = sy.connect()
                val code = sy.ensureFriendCode(_state.value.sync.friendCode.takeIf { _state.value.sync.uid == uid })
                sync = sy
                commit(_state.value.copy(sync = _state.value.sync.copy(uid = uid, friendCode = code)))
                webClientId = sy.webClientId
                publishNow()
                restartObserver()
                _sync.value = SyncStatus.Online(code)
            } catch (e: SyncException) {
                _sync.value = SyncStatus.Failed(e.message ?: "Hata")
            } catch (e: Exception) {
                _sync.value = SyncStatus.Failed("Firebase hatası: ${e.message}")
            }
        }
    }

    /** OAuth client for "Sign in with Google", known once connected. */
    var webClientId: String? = null
        private set

    /** Links this account to Google with an ID token from Credential Manager. */
    fun linkGoogle(idToken: String, onDone: (Boolean) -> Unit = {}) {
        val sy = sync ?: run { toast("Önce senkron bağlanmalı."); onDone(false); return }
        viewModelScope.launch {
            try {
                val link = sy.linkGoogle(idToken)
                val switched = link.uid != _state.value.sync.uid
                commit(_state.value.copy(sync = _state.value.sync.copy(googleEmail = link.email)))
                if (switched) {
                    // Signed in to an existing account (e.g. after reinstalling): reconnect as that user.
                    stopSync()
                    connectWith(sy)
                }
                toast("Google hesabı bağlandı: ${link.email}")
                onDone(true)
            } catch (e: SyncException) {
                toast(e.message ?: "Google ile bağlanılamadı"); onDone(false)
            }
        }
    }

    private fun stopSync() {
        observer?.close(); observer = null; observedUids = emptyList()
        sync = null
        publishJob?.cancel()
    }

    private suspend fun publishNow() {
        val sy = sync ?: return
        val p = _state.value.profile ?: return
        val s = _state.value
        sy.publish(MyPublicData(p.name, p.gender, p.look, Game.recentDays(s, today), Game.recentVerified(s, today), s.gym))
    }

    private fun schedulePublish() {
        publishJob?.cancel()
        publishJob = viewModelScope.launch {
            delay(1500) // batch quick tick/untick bursts into one write
            try { publishNow() } catch (e: SyncException) { toast(e.message ?: "Senkron hatası") }
        }
    }

    private fun restartObserver() {
        val sy = sync ?: return
        val uids = remoteUids(_state.value)
        if (observer != null && uids == observedUids) return
        observer?.close()
        observedUids = uids
        observer = sy.observe(
            uids,
            onFriends = { users -> onFriends(users.filter { it.uid in observedUids }) },
            onIncoming = { added, removed -> onIncoming(added, removed) },
            onError = { toast(it) },
            onPoke = { from, emoji -> onPoke(from, emoji) },
            onVisitors = { v -> remoteVisitors.value = v; refreshVisitors() },
        )
    }

    // ---- Gym visitors (live presence) ----

    private fun refreshVisitors() {
        val now = nowMs()
        val fresh = remoteVisitors.value.filter { it.seenAt == 0L || now - it.seenAt < VISITOR_TTL_MS }
        val names = _state.value.friends.filter { it.remoteUid != null }.associate { it.remoteUid to it.name }
        _visitors.value = fresh.map { v -> names[v.uid]?.let { v.copy(name = it) } ?: v } + demoVisitors.value
    }

    /**
     * Call while my gym is on screen. Drops stale presence and lets demo friends wander in now and then,
     * so the feature is visible without a second phone.
     */
    fun gymOpened(open: Boolean) {
        gymJob?.cancel()
        if (!open) { demoVisitors.value = emptyList(); refreshVisitors(); return }
        gymJob = viewModelScope.launch {
            var t = 0
            while (true) {
                delay(5000); t++
                val demo = _state.value.friends.filter { it.remoteUid == null }
                val cur = demoVisitors.value
                if (cur.isNotEmpty() && rnd.nextDouble() < 0.12) demoVisitors.value = cur.drop(1)
                else if (demo.isNotEmpty() && cur.size < 2 && (t == 1 || rnd.nextDouble() < 0.2)) {
                    val f = demo[rnd.nextInt(demo.size)]
                    if (cur.none { it.uid == "demo-${f.id}" }) demoVisitors.value = cur + Visitor("demo-${f.id}", f.name, f.look)
                }
                refreshVisitors()
            }
        }
    }

    /** I'm looking at [friend]'s gym (null = left). Real friends see me in their gym while this runs. */
    fun visitFriendGym(friend: Friend?) {
        visitJob?.cancel()
        val sy = sync
        val p = _state.value.profile ?: return
        val uid = friend?.remoteUid
        visitJob = viewModelScope.launch {
            try {
                if (uid == null) { sy?.setVisiting(null, p.name, p.look); return@launch }
                while (true) {
                    sy?.setVisiting(uid, p.name, p.look)
                    delay(VISITOR_HEARTBEAT_MS)
                }
            } catch (_: SyncException) {
                // Presence is best-effort.
            }
        }
    }

    private fun onFriends(users: List<RemoteUser>) {
        val key = today.key()
        val before = _state.value.friends.associate { it.remoteUid to it.remoteDays[key].orEmpty().size }
        commit(Game.mergeRemoteFriends(_state.value, users))
        users.filter { (before[it.uid] ?: 4) < 4 && it.days[key].orEmpty().size >= 4 }
            .forEach { alert("${it.name} bugün 4/4 yaptı! Sıra sende 💪") }
    }

    private fun onPoke(fromUid: String, emoji: String) {
        val f = _state.value.friends.firstOrNull { it.remoteUid == fromUid } ?: return
        showBubble(f.id, emoji)
        alert(pokeText(f.name, emoji))
    }

    private fun showBubble(friendId: Long, emoji: String) {
        _bubbles.update { it + (friendId to emoji) }
        viewModelScope.launch {
            delay(8000)
            _bubbles.update { if (it[friendId] == emoji) it - friendId else it }
        }
    }

    /** Sends a friend an emoji reaction. Demo friends answer with one of their own. */
    fun poke(friendId: Long, emoji: String) {
        val f = _state.value.friends.firstOrNull { it.id == friendId } ?: return
        val uid = f.remoteUid
        if (uid == null) {
            toast("$emoji ${f.name}'a gönderildi")
            viewModelScope.launch {
                delay(2500)
                val back = POKES[rnd.nextInt(POKES.size)]
                showBubble(f.id, back)
                alert(pokeText(f.name, back))
            }
            return
        }
        viewModelScope.launch {
            try { sync?.poke(uid, emoji); toast("$emoji ${f.name}'a gönderildi") } catch (e: SyncException) { toast(e.message ?: "Gönderilemedi") }
        }
    }

    private fun onIncoming(added: List<String>, removed: List<String>) {
        if (removed.isNotEmpty()) {
            commit(_state.value.copy(friends = _state.value.friends.filterNot { it.remoteUid in removed }))
        }
        val newOnes = added.filter { uid -> _state.value.friends.none { it.remoteUid == uid } }
        if (newOnes.isEmpty()) return
        viewModelScope.launch {
            try {
                val users = sync?.fetch(newOnes).orEmpty()
                commit(Game.mergeRemoteFriends(_state.value, users))
                users.forEach { alert("${it.name} seni arkadaş olarak ekledi!") }
            } catch (e: SyncException) { toast(e.message ?: "Senkron hatası") }
        }
    }

    fun addFriendByCode(code: String, onDone: (Boolean) -> Unit = {}) {
        val sy = sync ?: run { toast("Önce Profil'den Firebase senkronunu aç."); onDone(false); return }
        viewModelScope.launch {
            try {
                val u = sy.addByCode(code)
                commit(Game.mergeRemoteFriends(_state.value, listOf(u)))
                toast("${u.name} eklendi!")
                onDone(true)
            } catch (e: SyncException) {
                toast(e.message ?: "Eklenemedi"); onDone(false)
            }
        }
    }

    override fun onCleared() { stopSync() }

    private fun apply(f: (AppState) -> Outcome) {
        val o = f(_state.value)
        commit(o.state)
        if (o.events.isNotEmpty()) _toasts.update { it + o.events }
    }

    /** Shows a message from the UI layer (e.g. a failed Google sign-in). */
    fun message(msg: String) = toast(msg)

    fun consumeToast() = _toasts.update { it.drop(1) }

    // ---- Onboarding / profile ----

    private fun applySandbox() {
        val s = _state.value
        if (sandbox && s.profile != null && !s.sandboxApplied) {
            commit(Sandbox.unlockAll(s, rnd))
            toast("Sandbox: 9.999.999 puan ve her şey açık!")
        }
    }

    /** Sandbox only: points back to the top, plus a few gold chests. */
    fun sandboxRefill() { if (sandbox) commit(Sandbox.refill(_state.value)) }

    /** Places all stored equipment automatically. */
    fun autoArrangeGym() = commit(Sandbox.autoArrange(_state.value))

    fun saveProfile(p: Profile) {
        val first = _state.value.profile == null
        commit(_state.value.copy(profile = p))
        applySandbox()
        if (first && sync == null) startSync()
    }

    fun updateAi(f: (AiSettings) -> AiSettings) = commit(_state.value.copy(ai = f(_state.value.ai)))

    fun updateNotifications(f: (NotificationSettings) -> NotificationSettings) =
        commit(_state.value.copy(notifications = f(_state.value.notifications)))

    // ---- Health Connect ----

    val healthAvailable: Boolean get() = health?.available() == true

    fun setHealthConnect(on: Boolean) {
        commit(_state.value.copy(healthConnect = on))
        if (on) syncHealth() else _lastHealth.value = null
    }

    /** Reads today's (and yesterday's late) Health Connect data and verifies tasks. Called on resume. */
    fun syncHealth() {
        val h = health ?: return
        if (!_state.value.healthConnect || _state.value.profile == null) return
        viewModelScope.launch {
            try {
                if (!h.available() || !h.hasPermissions()) return@launch
                val now = clock()
                val yesterday = h.read(today.minusDays(1))
                this@AppModel.apply { Game.applyHealth(it, today.minusDays(1), yesterday.copy(sleepMinutes = null), now) }
                val day = h.read(today)
                _lastHealth.value = day
                this@AppModel.apply { Game.applyHealth(it, today, day, now) }
            } catch (e: Exception) {
                toast("Health Connect okunamadı: ${e.message}")
            }
        }
    }

    fun resetAll() { stopSync(); _sync.value = SyncStatus.Off; commit(AppState()) }

    // ---- Tasks ----

    fun toggleMain(task: MainTask) = apply { Game.toggleMain(it, today, task, clock()) }
    fun toggleSide(id: Long) = apply { Game.toggleSide(it, today, id) }
    fun addSideQuest(title: String, perWeek: Int, autoSteps: Int? = null) {
        if (title.isNotBlank()) commit(Game.addSideQuest(_state.value, title, perWeek, autoSteps))
    }
    fun removeSideQuest(id: Long) = commit(Game.removeSideQuest(_state.value, id))

    // ---- Friends ----

    fun addFriend(name: String, gender: Gender) { if (name.isNotBlank()) commit(Game.addFriend(_state.value, name, gender, rnd)) }
    fun removeFriend(id: Long) {
        val f = _state.value.friends.firstOrNull { it.id == id } ?: return
        commit(Game.removeFriend(_state.value, id))
        val uid = f.remoteUid ?: return
        viewModelScope.launch { try { sync?.unfriend(uid) } catch (e: SyncException) { toast(e.message ?: "Hata") } }
    }

    // ---- Gym & shop ----

    fun buyChest(t: ChestTier) = apply { Game.buyChest(it, t) }
    fun buyItem(id: String) = apply { Game.buyItem(it, id) }
    fun upgradeGym() = apply { Game.upgradeGym(it) }
    fun wall(c: Int) = apply { Game.buyOrApplyWall(it, c) }
    fun floor(c: Int) = apply { Game.buyOrApplyFloor(it, c) }
    fun place(uid: Long, x: Int, y: Int) = commit(Game.place(_state.value, uid, x, y))
    fun storeItem(uid: Long) = commit(Game.store(_state.value, uid))

    fun buyCosmetic(id: String) = apply { Game.buyCosmetic(it, id) }

    fun openChest(t: ChestTier): GymItemDef? {
        val r = Game.openChest(_state.value, t, rnd) ?: return null
        commit(r.first)
        return r.second
    }

    // ---- Meals ----

    fun sendMealMessage(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        send(ChatMsg(true, t))
    }

    /** Sends a JPEG photo of the meal (with an optional note) to the assistant. A photo starts a new meal. */
    fun sendMealPhoto(jpeg: ByteArray, caption: String = "") {
        if (_chat.value.result != null) _chat.value = MealChat()
        send(ChatMsg(true, caption.trim().ifBlank { "Fotoğraftaki öğünün kalori ve makrolarını hesapla." }, jpeg))
    }

    private fun send(msg: ChatMsg) {
        if (_chat.value.loading) return
        val msgs = _chat.value.messages + msg
        _chat.value = MealChat(messages = msgs, loading = true)
        viewModelScope.launch {
            try {
                val reply = aiFactory(_state.value.ai, firebaseConfig).ask(msgs)
                _chat.update {
                    when (reply) {
                        is AiReply.Question -> it.copy(messages = it.messages + ChatMsg(false, reply.text), loading = false)
                        is AiReply.Result -> it.copy(
                            messages = it.messages + ChatMsg(false, resultSummary(reply)),
                            loading = false, result = reply,
                        )
                    }
                }
            } catch (e: AiException) {
                _chat.update { it.copy(loading = false, error = e.message) }
            } catch (e: Exception) {
                _chat.update { it.copy(loading = false, error = "Beklenmeyen hata: ${e.message}") }
            }
        }
    }

    private fun resultSummary(r: AiReply.Result) = buildString {
        r.items.forEach { append("${it.name} ${it.amount}: ${it.kcal} kcal\n") }
        append("Toplam ${r.kcal} kcal · P ${r.protein}g · K ${r.carbs}g · Y ${r.fat}g")
        if (r.note.isNotBlank()) append("\n${r.note}")
    }

    fun addMealFromResult(type: String) {
        val r = _chat.value.result ?: return
        val name = r.items.joinToString(", ") { it.name }.ifBlank { type }
        commit(Game.addMeal(_state.value, today, Meal(0, name, r.kcal, r.protein, r.carbs, r.fat, type)))
        _toasts.update { it + "$type eklendi: ${r.kcal} kcal" }
        _chat.value = MealChat()
    }

    fun addManualMeal(meal: Meal) = commit(Game.addMeal(_state.value, today, meal))

    /** Re-adds a favourite or recent meal to today in one tap. */
    fun quickAdd(meal: Meal) {
        commit(Game.addMeal(_state.value, today, meal.copy(id = 0)))
        toast("${meal.name} eklendi: ${meal.kcal} kcal")
    }

    fun toggleFavorite(meal: Meal) = commit(Game.toggleFavorite(_state.value, meal))
    fun removeMeal(id: Long) = commit(Game.removeMeal(_state.value, today, id))
    fun resetChat() { _chat.value = MealChat() }
}
