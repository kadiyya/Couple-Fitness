package com.couplefitness.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.couplefitness.app.ai.AiException
import com.couplefitness.app.ai.FirebaseMealAi
import com.couplefitness.app.ai.MealAi
import com.couplefitness.app.data.AiProvider
import com.couplefitness.app.data.Store
import com.couplefitness.app.health.HealthConnectSource
import com.couplefitness.app.notify.Notifier
import com.couplefitness.app.notify.ReminderWorker
import com.couplefitness.app.sync.FirebaseApps
import com.couplefitness.app.sync.FirebaseFriendSync
import com.couplefitness.app.ui.screens.*
import com.couplefitness.app.ui.theme.Retro
import com.couplefitness.app.ui.theme.RetroTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val file = File(filesDir, "state.json")
        val ctx = applicationContext
        Notifier.createChannels(ctx)
        ReminderWorker.schedule(ctx)
        setContent {
            model = viewModel {
                AppModel(
                    Store(file),
                    aiFactory = { ai, cfg ->
                        if (ai.provider == AiProvider.GOOGLE) {
                            if (cfg.isBlank()) throw AiException("Google (Gemini) için önce Profil → Firebase / Google bağlantısını kur.")
                            FirebaseMealAi(FirebaseApps.get(ctx, cfg), ai.geminiModel.ifBlank { "gemini-2.5-flash" })
                        } else MealAi.from(ai)
                    },
                    syncFactory = { cfg -> FirebaseFriendSync(ctx, cfg) },
                    builtInFirebaseConfig = BuildConfig.FIREBASE_CONFIG,
                    health = HealthConnectSource(ctx),
                    notifier = { title, text -> Notifier.post(ctx, (System.currentTimeMillis() % 100000).toInt() + 10, title, text, friends = true) },
                    sandbox = BuildConfig.SANDBOX,
                )
            }
            RetroTheme { App(model!!) }
        }
    }

    private var model: AppModel? = null

    override fun onStart() { super.onStart(); model?.inForeground = true }
    override fun onStop() { super.onStop(); model?.inForeground = false }
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Görevler", Icons.Default.CheckBox),
    STREAK("Seri", Icons.Default.LocalFireDepartment),
    CALENDAR("Takvim", Icons.Default.CalendarMonth),
    GYM("Salon", Icons.Default.FitnessCenter),
    SHOP("Mağaza", Icons.Default.Storefront),
    PROFILE("Profil", Icons.Default.Person),
}

@Composable
fun App(model: AppModel, startTab: Tab = Tab.HOME) {
    val state by model.state.collectAsStateWithLifecycle()
    val chat by model.chat.collectAsStateWithLifecycle()
    val toasts by model.toasts.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(startTab) }
    val snackbar = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.settle(); model.syncHealth() }
    // Ask once per launch for notification permission (Android 13+) while reminders are on.
    val ctx = LocalContext.current
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(state.profile != null) {
        if (state.profile != null && state.notifications.reminders && Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(ctx)) {
            askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(toasts.firstOrNull()) {
        val t = toasts.firstOrNull() ?: return@LaunchedEffect
        snackbar.showSnackbar(t, duration = SnackbarDuration.Short)
        model.consumeToast()
    }

    Surface(Modifier.fillMaxSize(), color = Retro.bg) {
        if (state.profile == null) {
            Box(Modifier.safeDrawingPadding()) { OnboardingScreen { model.saveProfile(it) } }
            return@Surface
        }
        Scaffold(
            containerColor = Retro.bg,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = Retro.panel) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t, onClick = { tab = t },
                            icon = { Icon(t.icon, t.label) }, label = { Text(t.label, fontSize = 9.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = Retro.gold, selectedIconColor = Retro.outline),
                        )
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).consumeWindowInsets(pad).imePadding()) {
                when (tab) {
                    Tab.HOME -> HomeScreen(model, state, chat)
                    Tab.STREAK -> StreakScreen(model, state)
                    Tab.CALENDAR -> CalendarScreen(state, model.clock())
                    Tab.GYM -> GymScreen(model, state)
                    Tab.SHOP -> ShopScreen(model, state)
                    Tab.PROFILE -> ProfileScreen(model, state)
                }
            }
        }
    }
}
