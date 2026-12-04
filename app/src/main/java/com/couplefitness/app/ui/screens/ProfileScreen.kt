package com.couplefitness.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefitness.app.AppModel
import com.couplefitness.app.SyncStatus
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.couplefitness.app.data.*
import com.couplefitness.app.domain.calcTargets
import com.couplefitness.app.ui.MascotBox
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro

@Composable
fun ProfileScreen(model: AppModel, state: AppState) {
    val p = state.profile ?: return
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("PROFİL", style = MaterialTheme.typography.titleLarge, color = Retro.gold)

        PixelPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MascotBox(p.look, null, 2, p.name, 100.dp)
                Spacer(Modifier.width(12.dp))
                LookEditor(p.look, Modifier.weight(1f)) { model.saveProfile(p.copy(look = it)) }
            }
        }

        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("BEDEN", fontWeight = FontWeight.Bold)
                var age by remember { mutableStateOf(p.age.toString()) }
                var h by remember { mutableStateOf(p.heightCm.toString()) }
                var w by remember { mutableStateOf(p.weightKg.toString()) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Yaş", age, Modifier.weight(1f)) { age = it }
                    NumField("Boy", h, Modifier.weight(1f)) { h = it }
                    NumField("Kilo", w, Modifier.weight(1f), decimal = true) { w = it }
                }
                var act by remember { mutableStateOf(p.activity) }
                var goal by remember { mutableStateOf(p.goal) }
                ChipRow(ActivityLevel.entries, act, { it.label }) { act = it }
                ChipRow(Goal.entries, goal, { it.label }) { goal = it }
                OutlinedButton({
                    val a = age.toIntOrNull() ?: return@OutlinedButton
                    val hh = h.toIntOrNull() ?: return@OutlinedButton
                    val ww = w.replace(',', '.').toDoubleOrNull() ?: return@OutlinedButton
                    val t = calcTargets(p.gender, a, hh, ww, act, goal)
                    model.saveProfile(p.copy(age = a, heightCm = hh, weightKg = ww, activity = act, goal = goal,
                        calorieTarget = t.kcal, proteinTarget = t.protein, carbTarget = t.carbs, fatTarget = t.fat))
                }) { Text("Kaydet ve hedefleri yeniden hesapla") }
            }
        }

        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("GÜNLÜK HEDEFLER (elle değiştirilebilir)", fontWeight = FontWeight.Bold)
                var kcal by remember(p.calorieTarget) { mutableStateOf(p.calorieTarget.toString()) }
                var pr by remember(p.proteinTarget) { mutableStateOf(p.proteinTarget.toString()) }
                var cb by remember(p.carbTarget) { mutableStateOf(p.carbTarget.toString()) }
                var ft by remember(p.fatTarget) { mutableStateOf(p.fatTarget.toString()) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumField("kcal", kcal, Modifier.weight(1.2f)) { kcal = it }
                    NumField("P g", pr, Modifier.weight(1f)) { pr = it }
                    NumField("K g", cb, Modifier.weight(1f)) { cb = it }
                    NumField("Y g", ft, Modifier.weight(1f)) { ft = it }
                }
                OutlinedButton({
                    model.saveProfile(p.copy(
                        calorieTarget = kcal.toIntOrNull()?.coerceIn(800, 6000) ?: p.calorieTarget,
                        proteinTarget = pr.toIntOrNull() ?: p.proteinTarget,
                        carbTarget = cb.toIntOrNull() ?: p.carbTarget,
                        fatTarget = ft.toIntOrNull() ?: p.fatTarget,
                    ))
                }) { Text("Hedefleri kaydet") }
                Text("Lakap saati: ${p.nicknameHour}:00 (bu saatten sonra 2 görevi tamamlamayan lakap alır)", fontSize = 12.sp)
                Slider(p.nicknameHour.toFloat(), { model.saveProfile(p.copy(nicknameHour = it.toInt())) }, valueRange = 12f..23f, steps = 10)
            }
        }

        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("YAPAY ZEKA (öğün hesaplayıcı)", fontWeight = FontWeight.Bold)
                val ai = state.ai
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(ai.provider == AiProvider.CLAUDE, { model.updateAi { it.copy(provider = AiProvider.CLAUDE) } }, { Text("Claude") })
                    FilterChip(ai.provider == AiProvider.GEMINI, { model.updateAi { it.copy(provider = AiProvider.GEMINI) } }, { Text("Gemini") })
                }
                if (ai.provider == AiProvider.CLAUDE) {
                    SecretField("Claude API anahtarı", ai.claudeKey) { v -> model.updateAi { it.copy(claudeKey = v) } }
                    OutlinedTextField(ai.claudeModel, { v -> model.updateAi { it.copy(claudeModel = v.trim()) } }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Anahtar: platform.claude.com → API Keys. Daha ucuz seçenek için model: claude-haiku-5-5", fontSize = 11.sp, color = Retro.dim)
                } else {
                    SecretField("Gemini API anahtarı", ai.geminiKey) { v -> model.updateAi { it.copy(geminiKey = v) } }
                    OutlinedTextField(ai.geminiModel, { v -> model.updateAi { it.copy(geminiModel = v.trim()) } }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Anahtar: aistudio.google.com → Get API key", fontSize = 11.sp, color = Retro.dim)
                }
                Text("Anahtar yalnızca bu cihazda saklanır ve sadece seçtiğin sağlayıcıya gönderilir.", fontSize = 11.sp, color = Retro.dim)
            }
        }

        SyncSection(model, state)

        TextButton({ confirmReset = true }) { Text("Tüm verileri sıfırla", color = Retro.red) }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Emin misin?") },
        text = { Text("Puanlar, seriler, salon ve öğünler silinecek.") },
        confirmButton = { TextButton({ model.resetAll(); confirmReset = false }) { Text("Sıfırla", color = Retro.red) } },
        dismissButton = { TextButton({ confirmReset = false }) { Text("Vazgeç") } },
    )
}

@Composable
private fun SecretField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { onChange(it.trim()) }, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SyncSection(model: AppModel, state: AppState) {
    val status by model.syncStatus.collectAsState()
    var editing by remember { mutableStateOf(state.sync.firebaseConfig.isBlank()) }
    var json by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    PixelPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ARKADAŞ SENKRONU (Firebase)", fontWeight = FontWeight.Bold)
            when (val st = status) {
                is SyncStatus.Online -> {
                    Text("Bağlı ✔", color = Retro.green)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Arkadaş kodun: ", fontSize = 13.sp)
                        Text(st.code, color = Retro.gold, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        TextButton({ clipboard.setText(AnnotatedString(st.code)) }) { Text("Kopyala") }
                    }
                    Text("Bu kodu arkadaşlarına gönder; Görevler → Arkadaş ekle → Kodla.", fontSize = 11.sp, color = Retro.dim)
                }
                is SyncStatus.Connecting -> Text("Bağlanıyor…", color = Retro.dim)
                is SyncStatus.Failed -> {
                    Text(st.message, color = Retro.red, fontSize = 12.sp)
                    OutlinedButton({ model.startSync() }) { Text("Tekrar dene") }
                }
                SyncStatus.Off -> Text("Kapalı. Arkadaşlarınla gerçek zamanlı seri için ücretsiz bir Firebase projesi bağla.", fontSize = 12.sp, color = Retro.dim)
            }
            if (editing) {
                Text(
                    "1) console.firebase.google.com → proje oluştur (ücretsiz Spark planı)\n" +
                        "2) Authentication → Anonim girişi aç\n" +
                        "3) Firestore Database → veritabanı oluştur, kuralları depodaki firestore.rules ile değiştir\n" +
                        "4) Android uygulaması ekle, paket adı: com.couplefitness.app\n" +
                        "5) google-services.json içeriğini aşağıya yapıştır",
                    fontSize = 11.sp, color = Retro.dim,
                )
                OutlinedTextField(
                    json, { json = it }, label = { Text("google-services.json içeriği") },
                    modifier = Modifier.fillMaxWidth().height(120.dp), textStyle = LocalTextStyle.current.copy(fontSize = 10.sp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ model.setFirebaseConfig(json); editing = false; json = "" }, enabled = json.isNotBlank()) { Text("Bağlan") }
                    if (state.sync.firebaseConfig.isNotBlank()) TextButton({ editing = false }) { Text("Vazgeç") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ editing = true }) { Text("Yapılandırmayı değiştir") }
                    TextButton({ model.setFirebaseConfig("") ; editing = true }) { Text("Bağlantıyı kes", color = Retro.red) }
                }
            }
        }
    }
}
