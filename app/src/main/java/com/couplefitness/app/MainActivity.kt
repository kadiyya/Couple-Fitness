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
import com.couplefitness.app.data.Store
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
        setContent {
            val model: AppModel = viewModel {
                AppModel(Store(file), syncFactory = { cfg -> FirebaseFriendSync(applicationContext, cfg) })
            }
            RetroTheme { App(model) }
        }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Görevler", Icons.Default.CheckBox),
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

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.settle() }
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
                            icon = { Icon(t.icon, t.label) }, label = { Text(t.label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = Retro.gold, selectedIconColor = Retro.outline),
                        )
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).consumeWindowInsets(pad).imePadding()) {
                when (tab) {
                    Tab.HOME -> HomeScreen(model, state, chat)
                    Tab.CALENDAR -> CalendarScreen(state, model.clock())
                    Tab.GYM -> GymScreen(model, state)
                    Tab.SHOP -> ShopScreen(model, state)
                    Tab.PROFILE -> ProfileScreen(model, state)
                }
            }
        }
    }
}
