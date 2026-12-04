package com.couplefitness.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.AppModel
import com.couplefitness.app.MealChat
import com.couplefitness.app.SyncStatus
import com.couplefitness.app.sync.FriendCodes
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.*
import com.couplefitness.app.ui.MascotBox
import com.couplefitness.app.ui.PixelBar
import com.couplefitness.app.ui.StatChip
import com.couplefitness.app.ui.pixel.moodFor
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(model: AppModel, state: AppState, chat: MealChat, initialPage: Int = 0, initialSheetOpen: Boolean = false) {
    val profile = state.profile ?: return
    val now = model.clock()
    val today = now.toLocalDate()
    val day = state.day(today)
    var showSheet by remember { mutableStateOf(initialSheetOpen) }
    var addFriend by remember { mutableStateOf(false) }
    var friendDetail by remember { mutableStateOf<Friend?>(null) }

    Column(Modifier.fillMaxSize()) {
        // ---- Header ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("FIT PALS", style = MaterialTheme.typography.titleLarge, color = Retro.gold, modifier = Modifier.weight(1f))
            StatChip("puan", "${state.points}", Retro.gold)
            StatChip("seri", "${state.personalStreak(today)}🔥", Retro.red)
            if (state.friends.isNotEmpty()) StatChip("ekip", "${state.groupStreak(today, now)}🤝", Retro.green)
        }

        // ---- Mascot boxes (me + friends) ----
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("mascots"),
        ) {
            item {
                val curse = curseFor(day.mainDone, today, now, profile.nicknameHour)
                MascotBox(profile.look, curse, moodFor(day.mainDone.size), displayName(profile.name, curse), 96.dp, highlight = true, badge = "${day.mainDone.size}/4")
            }
            items(state.friends, key = { it.id }) { f ->
                val done = friendDone(f, today, now)
                val curse = curseFor(done, today, now, profile.nicknameHour)
                MascotBox(f.look, curse, moodFor(done.size), displayName(f.name, curse), 96.dp, badge = "${done.size}/4") { friendDetail = f }
            }
            item {
                Column(Modifier.clickable { addFriend = true }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(96.dp).border(3.dp, Retro.red.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.Add, "Arkadaş ekle", tint = Retro.dim, modifier = Modifier.size(36.dp)) }
                    Text("Arkadaş ekle", style = MaterialTheme.typography.labelMedium, color = Retro.dim)
                }
            }
        }

        // ---- Tasks pager (main | side quests) ----
        val pager = rememberPagerState(initialPage) { 2 }
        val scope = rememberCoroutineScope()
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            listOf("GÜNLÜK GÖREVLER", "YAN GÖREVLER").forEachIndexed { i, t ->
                Text(
                    t,
                    Modifier.weight(1f).clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .background(if (pager.currentPage == i) Retro.blue else Retro.panel)
                        .border(2.dp, Retro.outline).padding(6.dp),
                    textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    color = if (pager.currentPage == i) Retro.outline else Retro.dim,
                )
            }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            if (page == 0) MainTasks(profile, day, model) else SideQuests(state, model)
        }

        // ---- Meal / calorie bar ----
        MealBar(profile, day, chat, onOpen = { showSheet = true }, onSend = { model.sendMealMessage(it); showSheet = true })
    }

    if (showSheet) MealSheet(model, chat, profile, day) { showSheet = false }
    if (addFriend) AddFriendDialog(model, { addFriend = false }) { n, g -> model.addFriend(n, g); addFriend = false }
    friendDetail?.let { f ->
        val done = friendDone(f, today, now)
        AlertDialog(
            onDismissRequest = { friendDetail = null },
            title = { Text(f.name) },
            text = {
                Column {
                    MainTask.entries.forEach { t -> Text((if (t in done) "✅ " else "⬜ ") + mainTaskTitle(t, f.gender)) }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (f.remoteUid != null) "Gerçek arkadaş · Firebase ile senkron"
                        else "Demo arkadaş: ilerlemesi cihazda simüle ediliyor.",
                        style = MaterialTheme.typography.bodySmall, color = Retro.dim,
                    )
                }
            },
            confirmButton = { TextButton({ friendDetail = null }) { Text("Tamam") } },
            dismissButton = { TextButton({ model.removeFriend(f.id); friendDetail = null }) { Text("Arkadaşı sil", color = Retro.red) } },
        )
    }
}

@Composable
private fun MainTasks(profile: Profile, day: DayLog, model: AppModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MainTask.entries.forEach { t ->
            val done = t in day.mainDone
            TaskCard(mainTaskTitle(t, profile.gender), done, "+${Rules.MAIN_TASK_POINTS}", Modifier.testTag("task_${t.name}")) { model.toggleMain(t) }
        }
        val n = day.mainDone.size
        Text(
            when {
                n >= 4 -> "Mükemmel gün! Maskotun bayram ediyor 🎉"
                n >= 2 -> "Seri bugün güvende. ${Rules.CHEST_EVERY_N_DAYS} günde bir sandık!"
                else -> "Seriyi korumak için en az 2 görev. Saat ${profile.nicknameHour}:00'dan sonra lakap takılır!"
            },
            color = Retro.dim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

@Composable
fun TaskCard(title: String, done: Boolean, reward: String, modifier: Modifier = Modifier, sub: String? = null, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth()
            .border(3.dp, Retro.outline)
            .background(if (done) Retro.blue else Retro.panel2)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(26.dp).border(3.dp, Retro.outline).background(if (done) Retro.gold else Retro.ink),
            contentAlignment = Alignment.Center,
        ) { if (done) Text("✓", color = Retro.outline, fontWeight = FontWeight.Black) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (done) Retro.outline else Retro.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            if (sub != null) Text(sub, color = if (done) Retro.outline else Retro.dim, fontSize = 11.sp)
        }
        Text(reward, color = if (done) Retro.outline else Retro.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SideQuests(state: AppState, model: AppModel) {
    val today = model.today
    val day = state.day(today)
    var adding by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.sideQuests.isEmpty()) item {
            Text("Kendi yan görevlerini ekle: yoga, kitap okuma, 10.000 adım… Sıklığını sen seç.", color = Retro.dim, modifier = Modifier.padding(vertical = 8.dp))
        }
        items(state.sideQuests, key = { it.id }) { q ->
            val cnt = state.sideCountThisWeek(q.id, today)
            val complete = cnt >= q.timesPerWeek
            Row(verticalAlignment = Alignment.CenterVertically) {
                TaskCard(
                    q.title, q.id in day.sideDone, "+${Rules.SIDE_CHECK_POINTS}",
                    Modifier.weight(1f),
                    sub = "Bu hafta $cnt/${q.timesPerWeek}" + (if (complete) " ✔ tamamlandı" else " · tamamlayınca +${Rules.SIDE_WEEKLY_DONE_POINTS}"),
                ) { model.toggleSide(q.id) }
                IconButton({ model.removeSideQuest(q.id) }) { Icon(Icons.Default.Delete, "Sil", tint = Retro.dim) }
            }
        }
        item {
            OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text("+ Yan görev ekle") }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (adding) AddSideQuestDialog({ adding = false }) { t, n -> model.addSideQuest(t, n); adding = false }
}

@Composable
private fun AddSideQuestDialog(onDismiss: () -> Unit, onAdd: (String, Int) -> Unit) {
    var title by remember { mutableStateOf("") }
    var perWeek by remember { mutableIntStateOf(3) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yeni yan görev") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(40) }, label = { Text("Görev (ör. Yoga yap)") }, singleLine = true)
                Text("Sıklık: haftada $perWeek kez" + if (perWeek == 7) " (her gün)" else "")
                Slider(perWeek.toFloat(), { perWeek = it.toInt() }, valueRange = 1f..7f, steps = 5)
            }
        },
        confirmButton = { TextButton({ onAdd(title, perWeek) }, enabled = title.isNotBlank()) { Text("Ekle") } },
        dismissButton = { TextButton(onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun AddFriendDialog(model: AppModel, onDismiss: () -> Unit, onAddDemo: (String, Gender) -> Unit) {
    val status by model.syncStatus.collectAsState()
    val online = status as? SyncStatus.Online
    var demo by remember { mutableStateOf(online == null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(Gender.MALE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arkadaş ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!demo, { demo = false }, { Text("Kodla (gerçek)") })
                    FilterChip(demo, { demo = true }, { Text("Demo") })
                }
                if (!demo) {
                    if (online == null) {
                        Text(
                            when (status) {
                                is SyncStatus.Connecting -> "Firebase'e bağlanılıyor…"
                                is SyncStatus.Failed -> "Senkron hatası: ${(status as SyncStatus.Failed).message}"
                                else -> "Gerçek arkadaş eklemek için önce Profil → Arkadaş Senkronu bölümünden Firebase'i bağla."
                            },
                            color = Retro.dim, style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Text("Senin kodun:", style = MaterialTheme.typography.bodySmall, color = Retro.dim)
                        Text(online.code, style = MaterialTheme.typography.headlineSmall, color = Retro.gold, modifier = Modifier.testTag("myCode"))
                        OutlinedTextField(
                            code, { code = FriendCodes.normalize(it).take(6) },
                            label = { Text("Arkadaşının kodu") }, singleLine = true, modifier = Modifier.testTag("friendCodeInput"),
                        )
                        Text("Biri senin kodunu girince ikiniz de birbirinizi görürsünüz.", style = MaterialTheme.typography.bodySmall, color = Retro.dim)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                } else {
                    OutlinedTextField(name, { name = it.take(16) }, label = { Text("İsim") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(gender == Gender.MALE, { gender = Gender.MALE }, { Text("Erkek") })
                        FilterChip(gender == Gender.FEMALE, { gender = Gender.FEMALE }, { Text("Kadın") })
                    }
                    Text("Demo arkadaşın ilerlemesi cihazda simüle edilir; denemek için.", style = MaterialTheme.typography.bodySmall, color = Retro.dim)
                }
            }
        },
        confirmButton = {
            if (demo) TextButton({ onAddDemo(name, gender) }, enabled = name.isNotBlank()) { Text("Ekle") }
            else TextButton(
                { busy = true; model.addFriendByCode(code) { ok -> busy = false; if (ok) onDismiss() } },
                enabled = online != null && code.length == 6 && !busy,
            ) { Text("Ekle") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Vazgeç") } },
    )
}

/** Launches the system speech recognizer in Turkish; returns null if none is installed. */
@Composable
fun rememberSpeechInput(onText: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    return {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ne yedin?")
        try { launcher.launch(i) } catch (e: ActivityNotFoundException) {
            android.widget.Toast.makeText(ctx, "Bu cihazda konuşma tanıma yok", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun MealBar(profile: Profile, day: DayLog, chat: MealChat, onOpen: () -> Unit, onSend: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val speak = rememberSpeechInput { text = it }
    val t = day.totals()
    PixelPanel(Modifier.fillMaxWidth().padding(8.dp), color = Color(0xFF1F4B3F), border = Retro.green, padding = 6.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
                Text("🍽 ${t.kcal} / ${profile.calorieTarget} kcal", fontWeight = FontWeight.Bold, color = Retro.ink, modifier = Modifier.weight(1f))
                Text("P ${t.protein}/${profile.proteinTarget}  K ${t.carbs}/${profile.carbTarget}  Y ${t.fat}/${profile.fatTarget}", fontSize = 10.sp, color = Retro.dim)
            }
            PixelBar(t.kcal / profile.calorieTarget.toFloat(), if (t.kcal > profile.calorieTarget * 1.1) Retro.red else Retro.green)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    text, { text = it }, Modifier.weight(1f).testTag("mealInput"),
                    placeholder = { Text("Ne yedin? ör. 2 yumurta, 1 dilim ekmek", fontSize = 12.sp) },
                    singleLine = true, textStyle = MaterialTheme.typography.bodyMedium,
                )
                IconButton(speak) { Icon(Icons.Default.Mic, "Sesle yaz", tint = Retro.green) }
                IconButton({ if (text.isNotBlank()) { onSend(text); text = "" } }, enabled = !chat.loading) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Gönder", tint = Retro.gold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealSheet(model: AppModel, chat: MealChat, profile: Profile, day: DayLog, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Retro.panel) {
        var text by remember { mutableStateOf("") }
        val speak = rememberSpeechInput { text = it }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Öğün Asistanı (${if (model.state.value.ai.provider == AiProvider.CLAUDE) "Claude" else "Gemini"})", style = MaterialTheme.typography.titleMedium, color = Retro.green)
            if (chat.messages.isEmpty()) Text("Yediğini yaz ya da söyle; yapay zeka kalori ve makroları hesaplasın. Gerekirse detay sorar.", color = Retro.dim)
            chat.messages.forEach { m ->
                Text(
                    m.text,
                    Modifier.fillMaxWidth(0.9f).align(if (m.fromUser) Alignment.End else Alignment.Start)
                        .border(2.dp, Retro.outline).background(if (m.fromUser) Retro.panel2 else Color(0xFF1F4B3F)).padding(8.dp),
                    fontSize = 13.sp,
                )
            }
            if (chat.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Retro.green)
            chat.error?.let { Text(it, color = Retro.red) }
            chat.result?.let {
                Text("Öğün olarak ekle:", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Kahvaltı", "Öğle", "Akşam", "Ara öğün").forEach { type ->
                        Button({ model.addMealFromResult(type) }) { Text(type) }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text(if (chat.messages.isEmpty()) "Ne yedin?" else "Cevabın…") }, singleLine = true)
                IconButton(speak) { Icon(Icons.Default.Mic, "Sesle yaz", tint = Retro.green) }
                IconButton({ model.sendMealMessage(text); text = "" }, enabled = !chat.loading && text.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Gönder", tint = Retro.gold)
                }
            }
            if (chat.messages.isNotEmpty()) TextButton(model::resetChat) { Text("Yeni öğün") }

            HorizontalDivider()
            val t = day.totals()
            Text("Bugünkü öğünler · ${t.kcal}/${profile.calorieTarget} kcal", fontWeight = FontWeight.Bold)
            Text(
                if (nutritionOnTarget(t, profile)) "Hedeftesin! Gün sonunda +${Rules.NUTRITION_BONUS} puan."
                else "Kalori ±%10 ve makrolar hedefe yakınsa gün sonunda +${Rules.NUTRITION_BONUS} puan.",
                color = Retro.dim, style = MaterialTheme.typography.bodySmall,
            )
            if (day.meals.isEmpty()) Text("Henüz öğün yok.", color = Retro.dim)
            day.meals.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${m.type}: ${m.name}", fontSize = 13.sp)
                        Text("${m.kcal} kcal · P ${m.protein} · K ${m.carbs} · Y ${m.fat}", fontSize = 11.sp, color = Retro.dim)
                    }
                    IconButton({ model.removeMeal(m.id) }) { Icon(Icons.Default.Delete, "Sil", tint = Retro.dim) }
                }
            }
        }
    }
}
