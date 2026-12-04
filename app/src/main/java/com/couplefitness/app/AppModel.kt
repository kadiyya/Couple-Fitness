package com.couplefitness.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefitness.app.ai.AiException
import com.couplefitness.app.ai.AiReply
import com.couplefitness.app.ai.ChatMsg
import com.couplefitness.app.ai.MealAi
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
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

class AppModel(
    private val store: Store?,
    initial: AppState? = null,
    val clock: () -> LocalDateTime = { LocalDateTime.now() },
    private val rnd: Random = Random.Default,
    private val aiFactory: (AiSettings) -> MealAi = { MealAi.from(it) },
    /** Builds the cloud sync from a google-services.json; null = sync unavailable (tests/previews). */
    private val syncFactory: ((String) -> FriendSync)? = null,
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

    init {
        settle()
        if (_state.value.sync.firebaseConfig.isNotBlank()) startSync()
    }

    /** Pays out bonuses for days that have ended. Call on start and when the app resumes. */
    fun settle() = apply { Game.settlePastDays(_state.value, today) }

    private fun commit(s: AppState) {
        val old = _state.value
        _state.value = s
        store?.save(s)
        if (sync != null && (old.days != s.days || old.profile != s.profile)) schedulePublish()
        if (sync != null && remoteUids(old) != remoteUids(s)) restartObserver()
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
        val cfg = _state.value.sync.firebaseConfig
        if (cfg.isBlank() || _state.value.profile == null) return
        _sync.value = SyncStatus.Connecting
        viewModelScope.launch {
            try {
                val sy = factory(cfg)
                val uid = sy.connect()
                val code = sy.ensureFriendCode(_state.value.sync.friendCode.takeIf { _state.value.sync.uid == uid })
                sync = sy
                commit(_state.value.copy(sync = _state.value.sync.copy(uid = uid, friendCode = code)))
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

    private fun stopSync() {
        observer?.close(); observer = null; observedUids = emptyList()
        sync = null
        publishJob?.cancel()
    }

    private suspend fun publishNow() {
        val sy = sync ?: return
        val p = _state.value.profile ?: return
        sy.publish(MyPublicData(p.name, p.gender, p.look, Game.recentDays(_state.value, today)))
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
            onFriends = { users -> commit(Game.mergeRemoteFriends(_state.value, users.filter { it.uid in observedUids })) },
            onIncoming = { added, removed -> onIncoming(added, removed) },
            onError = { toast(it) },
        )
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
                users.forEach { toast("${it.name} seni arkadaş olarak ekledi!") }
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

    fun consumeToast() = _toasts.update { it.drop(1) }

    // ---- Onboarding / profile ----

    fun saveProfile(p: Profile) {
        val first = _state.value.profile == null
        commit(_state.value.copy(profile = p))
        if (first && sync == null) startSync()
    }

    fun updateAi(f: (AiSettings) -> AiSettings) = commit(_state.value.copy(ai = f(_state.value.ai)))

    fun resetAll() { stopSync(); _sync.value = SyncStatus.Off; commit(AppState()) }

    // ---- Tasks ----

    fun toggleMain(task: MainTask) = apply { Game.toggleMain(it, today, task, clock()) }
    fun toggleSide(id: Long) = apply { Game.toggleSide(it, today, id) }
    fun addSideQuest(title: String, perWeek: Int) { if (title.isNotBlank()) commit(Game.addSideQuest(_state.value, title, perWeek)) }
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

    fun openChest(t: ChestTier): GymItemDef? {
        val r = Game.openChest(_state.value, t, rnd) ?: return null
        commit(r.first)
        return r.second
    }

    // ---- Meals ----

    fun sendMealMessage(text: String) {
        val t = text.trim()
        if (t.isEmpty() || _chat.value.loading) return
        val msgs = _chat.value.messages + ChatMsg(true, t)
        _chat.value = MealChat(messages = msgs, loading = true)
        viewModelScope.launch {
            try {
                val reply = aiFactory(_state.value.ai).ask(msgs)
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
    fun removeMeal(id: Long) = commit(Game.removeMeal(_state.value, today, id))
    fun resetChat() { _chat.value = MealChat() }
}
