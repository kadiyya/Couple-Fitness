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
import com.couplefitness.app.domain.Badges
import com.couplefitness.app.domain.Cosmetics
import com.couplefitness.app.domain.HealthDay
import com.couplefitness.app.health.HealthConnectSource
import com.couplefitness.app.ui.requestGoogleIdToken
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.health.connect.client.PermissionController
import kotlinx.coroutines.launch
import com.couplefitness.app.ui.MascotBox
import com.couplefitness.app.ui.theme.PixelPanel
import com.couplefitness.app.ui.theme.Retro

@Composable
fun ProfileScreen(model: AppModel, state: AppState) {
    val p = state.profile ?: return
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("PROFİL", style = MaterialTheme.typography.titleLarge, color = Retro.gold)
        if (model.sandbox) {
            PixelPanel(Modifier.fillMaxWidth().testTag("sandboxPanel"), color = Retro.panel2, border = Retro.gold) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🧪 SANDBOX SÜRÜMÜ", fontWeight = FontWeight.Bold, color = Retro.gold)
                    Text("Her şey açık: tüm aksesuarlar, en büyük salon, her eşya, tüm renkler ve rozetler. Puanın bitmez.", fontSize = 12.sp, color = Retro.dim)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ model.sandboxRefill() }) { Text("Puanı doldur") }
                        OutlinedButton({ model.autoArrangeGym() }) { Text("Salonu diz") }
                    }
                }
            }
        }

        PixelPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MascotBox(p.look, null, 2, p.name, 100.dp)
                Spacer(Modifier.width(12.dp))
                LookEditor(
                    p.look, Modifier.weight(1f),
                    hats = Cosmetics.owned(state, Cosmetics.Slot.HAT), glasses = Cosmetics.owned(state, Cosmetics.Slot.GLASSES),
                ) { model.saveProfile(p.copy(look = it)) }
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

        BadgesPanel(state)

        GoogleSection(model, state)

        HealthSection(model, state)

        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("BİLDİRİMLER", fontWeight = FontWeight.Bold)
                val n = state.notifications
                SwitchRow("Lakap saatinden 1 saat önce hatırlat", n.reminders) { v -> model.updateNotifications { it.copy(reminders = v) } }
                SwitchRow("Arkadaş bildirimleri (dürtme, 4/4, ekleme)", n.friendAlerts) { v -> model.updateNotifications { it.copy(friendAlerts = v) } }
            }
        }

        PixelPanel(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("YAPAY ZEKA (öğün hesaplayıcı)", fontWeight = FontWeight.Bold)
                val ai = state.ai
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(ai.provider == AiProvider.GOOGLE, { model.updateAi { it.copy(provider = AiProvider.GOOGLE) } }, { Text("Google") })
                    FilterChip(ai.provider == AiProvider.CLAUDE, { model.updateAi { it.copy(provider = AiProvider.CLAUDE) } }, { Text("Claude") })
                    FilterChip(ai.provider == AiProvider.GEMINI, { model.updateAi { it.copy(provider = AiProvider.GEMINI) } }, { Text("Gemini key") })
                }
                if (ai.provider == AiProvider.GOOGLE) {
                    Text(
                        "API anahtarı gerekmez: Gemini, Firebase projen üzerinden ücretsiz kotayla çalışır. " +
                            "Yukarıdan Google ile bağlanman yeterli." +
                            if (model.firebaseConfig.isBlank()) "\n⚠ Önce Firebase bağlantısı gerekli (aşağıda)." else "",
                        fontSize = 12.sp, color = Retro.dim,
                    )
                } else if (ai.provider == AiProvider.CLAUDE) {
                    SecretField("Claude API anahtarı", ai.claudeKey) { v -> model.updateAi { it.copy(claudeKey = v) } }
                    OutlinedTextField(ai.claudeModel, { v -> model.updateAi { it.copy(claudeModel = v.trim()) } }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Anahtar: platform.claude.com → API Keys. Daha ucuz seçenek için model: claude-haiku-5-5", fontSize = 11.sp, color = Retro.dim)
                } else {
                    SecretField("Gemini API anahtarı", ai.geminiKey) { v -> model.updateAi { it.copy(geminiKey = v) } }
                    OutlinedTextField(ai.geminiModel, { v -> model.updateAi { it.copy(geminiModel = v.trim()) } }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Anahtar: aistudio.google.com → Get API key", fontSize = 11.sp, color = Retro.dim)
                }
                if (ai.provider != AiProvider.GOOGLE) Text("Anahtar yalnızca bu cihazda saklanır ve sadece seçtiğin sağlayıcıya gönderilir. Claude'u Google hesabıyla kullanmanın yolu yok; anahtar gerekir.", fontSize = 11.sp, color = Retro.dim)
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
    val builtIn = model.builtInFirebaseConfig.isNotBlank()
    var editing by remember { mutableStateOf(state.sync.firebaseConfig.isBlank() && !builtIn) }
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
            if (builtIn && state.sync.firebaseConfig.isBlank() && !editing) {
                Text("Uygulamaya gömülü Firebase projesi kullanılıyor.", fontSize = 11.sp, color = Retro.dim)
            }
            if (editing) {
                Text(
                    "1) console.firebase.google.com → proje oluştur (ücretsiz Spark planı)\n" +
                        "2) Authentication → Anonim ve Google girişini aç\n" +
                        "3) Firestore Database → veritabanı oluştur, kuralları depodaki firestore.rules ile değiştir\n" +
                        "4) AI Logic → Get started → Gemini Developer API (ücretsiz)\n" +
                        "5) Android uygulaması ekle, paket adı: com.couplefitness.app, SHA-1 parmak izini gir (README)\n" +
                        "6) google-services.json içeriğini aşağıya yapıştır",
                    fontSize = 11.sp, color = Retro.dim,
                )
                OutlinedTextField(
                    json, { json = it }, label = { Text("google-services.json içeriği") },
                    modifier = Modifier.fillMaxWidth().height(120.dp), textStyle = LocalTextStyle.current.copy(fontSize = 10.sp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ model.setFirebaseConfig(json); editing = false; json = "" }, enabled = json.isNotBlank()) { Text("Bağlan") }
                    if (state.sync.firebaseConfig.isNotBlank() || builtIn) TextButton({ editing = false }) { Text("Vazgeç") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ editing = true }) { Text(if (builtIn && state.sync.firebaseConfig.isBlank()) "Başka proje kullan" else "Yapılandırmayı değiştir") }
                    if (state.sync.firebaseConfig.isNotBlank()) TextButton({ model.setFirebaseConfig(""); editing = !builtIn }) {
                        Text(if (builtIn) "Gömülü projeye dön" else "Bağlantıyı kes", color = Retro.red)
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 13.sp)
        Switch(checked, onChange)
    }
}

@Composable
private fun BadgesPanel(state: AppState) {
    PixelPanel(Modifier.fillMaxWidth().testTag("badges")) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ROZETLER (${state.badges.size}/${Badges.all.size})", fontWeight = FontWeight.Bold)
            Badges.all.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { b ->
                        val got = b.id in state.badges
                        Column(
                            Modifier.weight(1f).border(2.dp, if (got) Retro.gold else Retro.outline)
                                .background(if (got) Retro.panel2 else Retro.bg).padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(if (got) b.icon else "🔒", fontSize = 20.sp)
                            Text(b.title, fontSize = 9.sp, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, fontWeight = FontWeight.Bold, color = if (got) Retro.ink else Retro.dim)
                            Text(b.desc, fontSize = 8.sp, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, color = Retro.dim)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** One-tap "Sign in with Google": keeps the account (and friend code) across reinstalls and unlocks Gemini. */
@Composable
private fun GoogleSection(model: AppModel, state: AppState) {
    val status by model.syncStatus.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    PixelPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("GOOGLE HESABI", fontWeight = FontWeight.Bold)
            val email = state.sync.googleEmail
            if (email != null) {
                Text("Bağlı: $email ✔", color = Retro.green)
                Text("Hesabın ve arkadaş kodun bu Google hesabına bağlı; telefon değişse de aynı kalır. Öğün asistanı (Gemini) anahtarsız çalışır.", fontSize = 11.sp, color = Retro.dim)
            } else {
                Text("Gmail hesabınla bağlan: öğün asistanı anahtarsız çalışsın, hesabın ve arkadaş kodun kaybolmasın.", fontSize = 12.sp, color = Retro.dim)
                val clientId = model.webClientId
                Button(
                    {
                        val id = clientId ?: return@Button
                        busy = true
                        scope.launch {
                            try {
                                val token = requestGoogleIdToken(ctx, id)
                                if (token != null) model.linkGoogle(token) { busy = false } else busy = false
                            } catch (e: IllegalStateException) {
                                busy = false; model.message(e.message ?: "Google girişi başarısız")
                            }
                        }
                    },
                    enabled = status is SyncStatus.Online && clientId != null && !busy,
                    modifier = Modifier.testTag("googleSignIn"),
                ) { Text("G  Google ile bağlan") }
                when {
                    status !is SyncStatus.Online -> Text("Önce aşağıdaki Firebase bağlantısı kurulmalı.", fontSize = 11.sp, color = Retro.dim)
                    clientId == null -> Text("Firebase konsolunda Authentication → Google girişini açıp google-services.json'u yeniden indir.", fontSize = 11.sp, color = Retro.red)
                }
            }
        }
    }
}

@Composable
private fun HealthSection(model: AppModel, state: AppState) {
    val ctx = LocalContext.current
    val last by model.lastHealth.collectAsState()
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isNotEmpty()) model.setHealthConnect(true)
        else model.message("İzin verilmedi; Health Connect ayarlarından açabilirsin.")
    }
    PixelPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("SAĞLIK VERİLERİ (Health Connect)", fontWeight = FontWeight.Bold)
            Text(
                "Saatin/telefonun kaydettiği uyku (≥7 sa 45 dk), egzersiz (≥20 dk) ve su verisi görevleri otomatik tikler; " +
                    "doğrulanan görev +25 bonus ve \"✓ doğrulandı\" işareti alır. Adım sayısı adım hedefli yan görevleri tikler. Veriler cihazdan çıkmaz; arkadaşların sadece ✓ işaretini görür.",
                fontSize = 11.sp, color = Retro.dim,
            )
            when {
                state.healthConnect -> {
                    Text("Açık ✔", color = Retro.green)
                    last?.let { Text(healthSummary(it), fontSize = 12.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ model.syncHealth() }) { Text("Şimdi eşitle") }
                        TextButton({ model.setHealthConnect(false) }) { Text("Kapat", color = Retro.red) }
                    }
                }
                model.healthAvailable -> Button({ launcher.launch(HealthConnectSource.PERMISSIONS) }) { Text("Health Connect'i bağla") }
                else -> {
                    Text("Bu cihazda Health Connect yok ya da güncel değil.", fontSize = 12.sp, color = Retro.red)
                    OutlinedButton({
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${HealthConnectSource.PROVIDER}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) { Text("Play Store'da aç") }
                }
            }
        }
    }
}

fun healthSummary(h: HealthDay): String = listOfNotNull(
    h.sleepMinutes?.let { "😴 ${it / 60} sa ${it % 60} dk" },
    h.exerciseMinutes?.let { "🏃 $it dk" },
    h.waterMl?.let { "💧 ${"%.1f".format(it / 1000.0)} L" },
    h.steps?.let { "👣 $it" },
).joinToString("  ").ifBlank { "Bugün için veri yok." }
