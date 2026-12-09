package com.couplefitness.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.AppModel
import com.couplefitness.app.data.AppState
import com.couplefitness.app.domain.*
import com.couplefitness.app.ui.PixelBar
import com.couplefitness.app.ui.pixel.ItemSprites
import com.couplefitness.app.ui.pixel.SpriteImage
import com.couplefitness.app.ui.pixel.flameSprite
import com.couplefitness.app.ui.pixel.portrait
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro
import com.couplefitness.app.ui.theme.rememberFrame
import java.time.LocalDateTime

private val weekdays = listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz")

/** Streaks page: my flame, this week, the team streak, a streak with each friend and the weekly ranking. */
@Composable
fun StreakScreen(model: AppModel, state: AppState) {
    val now = model.clock()
    val today = now.toLocalDate()
    val frame = rememberFrame(160)
    var addFriend by remember { mutableStateOf(false) }
    val streak = state.personalStreak(today)
    val todayDone = state.day(today).qualifies()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp).testTag("streakScreen"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ---- Big flame ----
        PixelPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SpriteImage(flameSprite(frame, todayDone), Modifier.size(width = 84.dp, height = 112.dp))
                Text("$streak", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = if (todayDone) Retro.gold else Retro.dim)
                Text("günlük seri", color = Retro.ink, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (todayDone) "Bugün serini korudun! 🔥 Yarın da en az 2 görev."
                    else "Bugün en az 2 görev yap, alevin yansın! (${state.day(today).mainDone.size}/2)",
                    fontSize = 12.sp, color = if (todayDone) Retro.green else Retro.red, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    state.weekFlames(today).forEachIndexed { i, lit ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(weekdays[i], fontSize = 10.sp, color = if (i == today.dayOfWeek.value - 1) Retro.gold else Retro.dim)
                            Box(
                                Modifier.size(32.dp).border(2.dp, Retro.outline).background(if (lit == true) Retro.panel2 else Retro.bg),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (lit) {
                                    true -> SpriteImage(flameSprite(frame + i, true), Modifier.size(22.dp))
                                    false -> Text("✕", color = Retro.red.copy(alpha = 0.6f), fontSize = 12.sp)
                                    null -> Unit
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("En uzun serin: ${com.couplefitness.app.domain.Badges.longestStreak(state)} gün", fontSize = 11.sp, color = Retro.dim)
            }
        }

        // ---- Team streak ----
        if (state.friends.isNotEmpty()) {
            val group = state.groupStreak(today, now)
            val tier = chestTierFor(group)
            val next = when { group < 3 -> 3; group < 7 -> 7; else -> null }
            PixelPanel(Modifier.fillMaxWidth().testTag("teamStreak")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SpriteImage(ItemSprites.chest(tier), Modifier.size(48.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("EKİP SERİSİ: $group gün 🤝", fontWeight = FontWeight.Bold)
                        Text("Herkes en az 2 görev yaptığı sürece sürer. Ödül sandığı: ${tier.label}", fontSize = 11.sp, color = Retro.dim)
                        if (next != null) {
                            PixelBar(group / next.toFloat(), Retro.gold, Modifier.fillMaxWidth())
                            Text("${next - group} gün sonra ${chestTierFor(next).label}", fontSize = 11.sp, color = Retro.gold)
                        }
                    }
                }
            }
        }

        // ---- Friend streaks ----
        PixelPanel(Modifier.fillMaxWidth().testTag("friendStreaks")) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ARKADAŞ SERİLERİ", fontWeight = FontWeight.Bold)
                if (state.friends.isEmpty()) Text("Bir arkadaş ekle; ikiniz de her gün en az 2 görev yaptıkça ortak seriniz büyür.", fontSize = 12.sp, color = Retro.dim)
                state.friends.map { pairStreak(state, it, now) }.sortedByDescending { it.days }.forEach { ps ->
                    FriendStreakRow(ps, frame) { model.poke(ps.friend.id, "👉") }
                }
                OutlinedButton({ addFriend = true }, Modifier.fillMaxWidth()) { Text("+ Arkadaş ekle") }
            }
        }

        if (state.friends.isNotEmpty()) Leaderboard(state, now)
    }
    if (addFriend) AddFriendDialog(model, { addFriend = false }) { n, g -> model.addFriend(n, g); addFriend = false }
}

@Composable
private fun FriendStreakRow(ps: PairStreak, frame: Int, onPoke: () -> Unit) {
    val both = ps.meToday && ps.themToday
    Row(
        Modifier.fillMaxWidth().border(2.dp, if (both) Retro.gold else Retro.outline).background(Retro.panel2).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpriteImage(portrait(ps.friend.look), Modifier.size(44.dp).border(2.dp, Retro.red))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(ps.friend.name, fontWeight = FontWeight.Bold)
            Text(
                when {
                    both -> "Bugün ikiniz de tamam ✓"
                    ps.meToday -> "${ps.friend.name} bekleniyor…"
                    ps.themToday -> "${ps.friend.name} hazır, sıra sende!"
                    else -> "İkiniz de 2 görev yapın"
                },
                fontSize = 11.sp, color = if (both) Retro.green else Retro.dim,
            )
        }
        SpriteImage(flameSprite(frame, ps.days > 0), Modifier.size(width = 22.dp, height = 30.dp))
        Text("${ps.days}", Modifier.padding(horizontal = 6.dp), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if (ps.days > 0) Retro.gold else Retro.dim)
        if (!ps.themToday) {
            Text(
                "👉", Modifier.border(2.dp, Retro.outline).background(Retro.panel).clickable(onClick = onPoke).padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("streakPoke_${ps.friend.id}"),
                fontSize = 18.sp,
            )
        }
    }
}

@Composable
private fun Leaderboard(state: AppState, now: LocalDateTime) {
    val rows = weeklyLeaderboard(state, now)
    PixelPanel(Modifier.fillMaxWidth().testTag("leaderboard")) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("BU HAFTANIN SIRALAMASI", fontWeight = FontWeight.Bold)
            rows.forEachIndexed { i, r ->
                Row(
                    Modifier.fillMaxWidth().background(if (r.isMe) Retro.panel2 else Color.Transparent).padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(listOf("🥇", "🥈", "🥉").getOrElse(i) { "${i + 1}." }, Modifier.width(30.dp), fontSize = 16.sp)
                    SpriteImage(portrait(r.look), Modifier.size(34.dp).border(2.dp, Retro.red))
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.name + if (r.isMe) " (sen)" else "", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${r.tasks} görev" + if (r.verified > 0) " · ${r.verified} ✓" else "", fontSize = 11.sp, color = Retro.dim)
                    }
                    Text("${r.score}", color = Retro.gold, fontWeight = FontWeight.Bold)
                }
            }
            Text("Pazartesiden beri tamamlanan görevler; Health Connect ile doğrulananlar +${Rules.VERIFIED_BONUS}.", fontSize = 10.sp, color = Retro.dim)
        }
    }
}
