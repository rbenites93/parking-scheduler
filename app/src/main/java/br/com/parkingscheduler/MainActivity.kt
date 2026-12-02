package br.com.parkingscheduler

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ClipDescription
import android.os.PersistableBundle
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val demoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
internal enum class Area(val title: String, val icon: Int) {
    HOME("Início", R.drawable.ic_home), HISTORY("Histórico", R.drawable.ic_history),
    CONFIG("Configuração", R.drawable.ic_settings), HELP("Ajuda", R.drawable.ic_help),
}

class MainActivity : ComponentActivity() {
    private lateinit var values: Preferences
    private lateinit var store: ConfigStore
    private val parkingApp get() = application as ParkingApplication
    private var online by mutableStateOf(false)
    private var permitted by mutableStateOf(false)
    private var candidates by mutableStateOf(emptyList<BookkerApp>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.WHITE),
        )
        values = Preferences(applicationContext)
        store = ConfigStore(values)
        setContent { ParkingTheme { ParkingScreen() } }
    }

    override fun onResume() {
        super.onResume()
        refreshDevice()
    }

    private fun refreshDevice() {
        online = hasInternet(this)
        permitted = BookkerIntegration.connected()
        candidates = bookkerApps(this)
    }

    private fun runNow(config: Config, demo: Boolean, scenario: DemoScenario) {
        val simulation = demo || !BookkerIntegration.available
        val run = execution.start(config, LocalDateTime.now(), simulation) ?: return
        if (simulation) {
            demoScope.launch {
                repeat(scenario.states.size) {
                    delay(if (it == 0) 400 else 800)
                    if (!execution.advanceSimulation(run.id, scenario)) return@launch
                }
            }
        } else {
            execution.update(run.id, Status.CHECKING_INTERNET)
            BookkerIntegration.start(this, run)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ParkingScreen() {
        var saved by remember { mutableStateOf(store.load()) }
        var config by remember { mutableStateOf(saved) }
        var area by rememberSaveable { mutableStateOf(Area.HOME) }
        var following by rememberSaveable { mutableStateOf(false) }
        var onboarding by rememberSaveable { mutableStateOf(values.read("onboarding_seen") != "true") }
        var useDemo by rememberSaveable { mutableStateOf(false) }
        var scenario by rememberSaveable { mutableStateOf(DemoScenario.EXISTING) }
        var activeScenario by rememberSaveable { mutableStateOf(DemoScenario.EXISTING) }
        var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
        var clearHistory by rememberSaveable { mutableStateOf(false) }
        val history by parkingApp.history.collectAsState()
        val selectedEntry = history.firstOrNull { it.key == selectedKey }
        val run by execution.state.collectAsState()
        val activeRun = run
        val running = activeRun?.status?.terminal == false
        val demo = useDemo || !BookkerIntegration.available
        val snackbars = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var today by remember { mutableStateOf(java.time.LocalDate.now()) }

        LaunchedEffect(Unit) {
            while (true) {
                today = java.time.LocalDate.now()
                delay(15_000)
            }
        }

        fun toast(text: String) {
            scope.launch { snackbars.showSnackbar(text) }
        }
        fun closeOnboarding() {
            values.write(mapOf("onboarding_seen" to "true"))
            onboarding = false
        }
        fun leaveDetails() {
            following = false
            selectedKey = null
        }

        val details = following && activeRun != null || selectedEntry != null
        BackHandler(details || area != Area.HOME) {
            if (details) leaveDetails() else area = Area.HOME
        }

        Scaffold(
            topBar = {
                if (details) TopAppBar(
                    title = { Text(if (selectedEntry != null) "Detalhes da execução" else "Acompanhamento") },
                    navigationIcon = { TextButton(onClick = ::leaveDetails) { Text("Voltar") } },
                )
            },
            bottomBar = {
                if (!details) NavigationBar {
                    Area.entries.forEach { item ->
                        NavigationBarItem(
                            selected = area == item,
                            onClick = { area = item },
                            icon = { AppIcon(item.icon) },
                            label = { Text(item.title, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbars) },
        ) { padding ->
            key(area, details) {
                Column(
                    Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when {
                        selectedEntry != null -> ExecutionDetails(selectedEntry, null, null,
                            onCopy = { copySummary(selectedEntry); toast("Resumo copiado.") },
                            onHome = { leaveDetails(); area = Area.HOME }, onCancel = {})
                        following && activeRun != null -> {
                            val entry = HistoryEntry.from(activeRun)
                            ExecutionDetails(entry, activeRun, activeScenario.takeIf { activeRun.demo },
                                onCopy = { copySummary(entry); toast("Resumo copiado.") },
                                onHome = { leaveDetails(); area = Area.HOME }, onCancel = execution::cancel)
                        }
                        area == Area.HOME -> Dashboard(
                            config = saved,
                            demo = demo,
                            online = online,
                            permitted = permitted,
                            today = today,
                            running = running,
                            latest = history.firstOrNull { it.demo == demo },
                            legacy = if (demo) null else values.read("last")?.takeIf(String::isNotBlank),
                            scenario = scenario,
                            onScenario = { scenario = it },
                            runNow = {
                                if (!running) {
                                    activeScenario = scenario
                                    runNow(saved, demo, scenario)
                                }
                                following = true
                            },
                            openLatest = { entry -> selectedKey = entry.key },
                            openConfig = { area = Area.CONFIG },
                        )
                        area == Area.HISTORY -> HistoryScreen(history, demo, { selectedKey = it.key }, { clearHistory = true })
                        area == Area.CONFIG -> Configuration(
                            config, saved, useDemo, candidates, online, permitted,
                            onChange = { config = it }, onDemo = { useDemo = it },
                            onSettings = { BookkerIntegration.settings(this@MainActivity) },
                            refresh = ::refreshDevice,
                            onSave = {
                                if (!validHours(config.start, config.end)) {
                                    toast("O horário limite deve ser posterior ao horário inicial.")
                                } else {
                                    if (saved.bookker != config.bookker || (saved.enabled && !config.enabled)) {
                                        if (run?.demo == false) execution.cancel()
                                    }
                                    store.save(config)
                                    saved = config
                                    toast("Configuração salva.")
                                }
                            },
                        )
                        else -> HelpScreen(demo)
                    }
                }
            }
        }
        if (onboarding) WelcomeDialog(demo, ::closeOnboarding)
        if (clearHistory) ConfirmDialog(
            "Limpar histórico?", "Os registros de consultas e simulações serão apagados deste aparelho.",
            "Limpar histórico", { clearHistory = false },
        ) {
            parkingApp.clearHistory()
            clearHistory = false
            toast("Histórico limpo.")
        }
    }

    private fun copySummary(entry: HistoryEntry) {
        val clip = ClipData.newPlainText("Resumo Parking Scheduler", entry.summary())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }
}
