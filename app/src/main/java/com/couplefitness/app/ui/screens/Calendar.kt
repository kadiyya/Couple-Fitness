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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.data.AppState
import com.couplefitness.app.data.MainTask
import com.couplefitness.app.domain.*
import com.couplefitness.app.ui.MascotBox
import com.couplefitness.app.ui.StatChip
import androidx.compose.ui.platform.testTag
import com.couplefitness.app.ui.pixel.ItemSprites
import com.couplefitness.app.ui.pixel.SpriteImage
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

private val months = listOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

@Composable
fun CalendarScreen(state: AppState, now: LocalDateTime) {
    val today = now.toLocalDate()
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    val profile = state.profile ?: return

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("TAKVİM", style = MaterialTheme.typography.titleLarge, color = Retro.gold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip("kişisel seri", "${state.personalStreak(today)} gün", Retro.red, Modifier.weight(1f))
            StatChip("ekip serisi", "${state.groupStreak(today, now)} gün", Retro.green, Modifier.weight(1f))
            StatChip("başarılı gün", "${state.days.values.count { it.qualifies() }}", Retro.blue, Modifier.weight(1f))
        }
        PixelPanel(Modifier.fillMaxWidth()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ month = month.minusMonths(1) }) { Text("◀") }
                    Text("${months[month.monthValue - 1]} ${month.year}", Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                    TextButton({ month = month.plusMonths(1) }) { Text("▶") }
                }
                Row {
                    listOf("Pt", "Sa", "Ça", "Pe", "Cu", "Ct", "Pz").forEach {
                        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Retro.dim, fontSize = 11.sp)
                    }
                }
                val first = month.atDay(1)
                val lead = first.dayOfWeek.value - 1
                val cells = lead + month.lengthOfMonth()
                for (row in 0 until (cells + 6) / 7) {
                    Row {
                        for (col in 0 until 7) {
                            val idx = row * 7 + col - lead
                            if (idx < 0 || idx >= month.lengthOfMonth()) Spacer(Modifier.weight(1f).aspectRatio(1f))
                            else {
                                val date = month.atDay(idx + 1)
                                DayCell(state, date, today, date == selected, Modifier.weight(1f)) { selected = date }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Legend(Retro.gold, "4/4"); Legend(Retro.green, "2-3"); Legend(Color(0xFF5E548E), "1"); Legend(Retro.red.copy(alpha = .5f), "kaçtı")
                }
            }
        }
        if (state.friends.isNotEmpty()) Leaderboard(state, now)
        val d = state.day(selected)
        PixelPanel(Modifier.fillMaxWidth(), color = Retro.panel2) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${selected.dayOfMonth} ${months[selected.monthValue - 1]}", fontWeight = FontWeight.Bold)
                MainTask.entries.forEach { t ->
                    Text((if (t in d.mainDone) "✅ " else "⬜ ") + mainTaskTitle(t, profile.gender) + if (t in d.verified) " ✓" else "", fontSize = 12.sp)
                }
                d.steps?.let { Text("👣 $it adım", fontSize = 12.sp, color = Retro.dim) }
                if (d.sideDone.isNotEmpty()) Text("Yan görevler: " + state.sideQuests.filter { it.id in d.sideDone }.joinToString { it.title }, fontSize = 12.sp, color = Retro.dim)
                val tot = d.totals()
                if (tot.kcal > 0) Text("Beslenme: ${tot.kcal} kcal" + if (d.nutritionBonusPaid) " ⭐ +20" else "", fontSize = 12.sp, color = Retro.dim)
                d.chestEarned?.let { Text("🎁 ${it.label} kazanıldı", color = Retro.gold, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun Legend(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(c).border(1.dp, Retro.outline)); Spacer(Modifier.width(3.dp)); Text(t, fontSize = 10.sp, color = Retro.dim)
    }
}

@Composable
private fun DayCell(state: AppState, date: LocalDate, today: LocalDate, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val d = state.days[date.key()]
    val n = d?.mainDone?.size ?: 0
    val bg = when {
        n >= 4 -> Retro.gold
        n >= 2 -> Retro.green
        n == 1 -> Color(0xFF5E548E)
        date.isBefore(today) && state.profile != null && state.days.isNotEmpty() && date >= LocalDate.parse(state.days.keys.min()) -> Retro.red.copy(alpha = .5f)
        else -> Retro.panel2
    }
    Box(
        modifier.aspectRatio(1f).padding(2.dp)
            .border(if (selected) 3.dp else if (date == today) 2.dp else 1.dp, if (selected) Retro.ink else if (date == today) Retro.gold else Retro.outline)
            .background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text("${date.dayOfMonth}", fontSize = 12.sp, color = if (n >= 2) Retro.outline else Retro.ink, fontWeight = FontWeight.Bold)
        d?.chestEarned?.let { SpriteImage(ItemSprites.chest(it), Modifier.size(14.dp).align(Alignment.TopEnd)) }
        if (d?.nutritionBonusPaid == true) Text("★", Modifier.align(Alignment.BottomStart).padding(1.dp), fontSize = 9.sp, color = Retro.outline)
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
                    MascotBox(r.look, null, 1, "", 34.dp)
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
