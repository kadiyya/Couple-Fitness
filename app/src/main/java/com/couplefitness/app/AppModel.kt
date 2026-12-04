package com.couplefitness.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefitness.app.ai.AiException
import com.couplefitness.app.ai.AiReply
import com.couplefitness.app.ai.ChatMsg
import com.couplefitness.app.ai.MealAi
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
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

class AppModel(
    private val store: Store?,
    initial: AppState? = null,
    val clock: () -> LocalDateTime = { LocalDateTime.now() },
    private val rnd: Random = Random.Default,
    private val aiFactory: (AiSettings) -> MealAi = { MealAi.from(it) },
) : ViewModel() {

    private val _state = MutableStateFlow(initial ?: store?.load() ?: AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    /** Short messages ("+100 puan", "Bronz Sandık kazandın") for a snackbar. */
    private val _toasts = MutableStateFlow<List<String>>(emptyList())
    val toasts: StateFlow<List<String>> = _toasts.asStateFlow()

    private val _chat = MutableStateFlow(MealChat())
    val chat: StateFlow<MealChat> = _chat.asStateFlow()

    val today: LocalDate get() = clock().toLocalDate()

    init { settle() }

    /** Pays out bonuses for days that have ended. Call on start and when the app resumes. */
    fun settle() = apply { Game.settlePastDays(_state.value, today) }

    private fun commit(s: AppState) {
        _state.value = s
        store?.save(s)
    }

    private fun apply(f: (AppState) -> Outcome) {
        val o = f(_state.value)
        commit(o.state)
        if (o.events.isNotEmpty()) _toasts.update { it + o.events }
    }

    fun consumeToast() = _toasts.update { it.drop(1) }

    // ---- Onboarding / profile ----

    fun saveProfile(p: Profile) = commit(_state.value.copy(profile = p))

    fun updateAi(f: (AiSettings) -> AiSettings) = commit(_state.value.copy(ai = f(_state.value.ai)))

    fun resetAll() = commit(AppState())

    // ---- Tasks ----

    fun toggleMain(task: MainTask) = apply { Game.toggleMain(it, today, task, clock()) }
    fun toggleSide(id: Long) = apply { Game.toggleSide(it, today, id) }
    fun addSideQuest(title: String, perWeek: Int) { if (title.isNotBlank()) commit(Game.addSideQuest(_state.value, title, perWeek)) }
    fun removeSideQuest(id: Long) = commit(Game.removeSideQuest(_state.value, id))

    // ---- Friends ----

    fun addFriend(name: String, gender: Gender) { if (name.isNotBlank()) commit(Game.addFriend(_state.value, name, gender, rnd)) }
    fun removeFriend(id: Long) = commit(Game.removeFriend(_state.value, id))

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
