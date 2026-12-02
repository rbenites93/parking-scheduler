package br.com.parkingscheduler

import android.app.KeyguardManager
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val dateDisplay = DateTimeFormatter.ofPattern("dd/MM/uuuu")
private val dateTimeDisplay = DateTimeFormatter.ofPattern("dd/MM/uuuu 'às' HH:mm")
private val demoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
private val orange = Color(0xFFAD4500)

class MainActivity : ComponentActivity() {
    private lateinit var values: Preferences
    private lateinit var store: ConfigStore
    private var online by mutableStateOf(false)
    private var permitted by mutableStateOf(false)
    private var candidates by mutableStateOf(emptyList<BookkerApp>())
    private var last by mutableStateOf("Nenhuma consulta registrada")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        values = Preferences(this)
        store = ConfigStore(values)
        last = values.read("last") ?: last
        lifecycleScope.launch {
            execution.state.collect { run ->
                if (run != null && run.status.terminal && !run.demo) {
                    last = "${run.at.format(dateTimeDisplay)} · ${run.status.label}"
                    values.write(mapOf("last" to last))
                }
            }
        }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = orange,
                primaryContainer = Color(0xFFFFDBC6),
                onPrimaryContainer = Color(0xFF3C1900),
                surface = Color(0xFFFFF9F5),
            )) {
                ParkingScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDevice()
    }

    private fun refreshDevice() {
        online = hasInternet(this)
        permitted = BookkerService.connected != null
        candidates = bookkerApps(this)
    }

    private fun runNow(config: Config, demo: Boolean, demoResult: Status) {
        val run = execution.start(config, LocalDateTime.now(), demo) ?: return
        execution.update(run.id, Status.CHECKING_INTERNET)
        if (demo) {
            demoScope.launch {
                delay(550)
                if (!execution.update(run.id, Status.OPENING, "Abertura simulada")) return@launch
                delay(550)
                if (!execution.update(run.id, Status.QUERYING, "Consulta simulada · próximos 30 dias")) return@launch
                delay(850)
                execution.update(run.id, demoResult)
            }
            return
        }
        refreshDevice()
        val service = BookkerService.connected
        val failure = prerequisiteFailure(online, service != null)
        if (failure != null) {
            execution.update(run.id, failure)
            return
        }
        val launch = candidates.firstOrNull { it.packageName == config.bookker }
            ?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
        if (launch == null) {
            execution.update(run.id, Status.ERROR, "Confirme o Bookker instalado em Configuração")
            return
        }
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            execution.update(run.id, Status.ERROR, "Desbloqueie a tela antes de executar")
            return
        }
        execution.update(run.id, Status.OPENING)
        runCatching {
            startActivity(launch)
            execution.update(run.id, Status.QUERYING)
            checkNotNull(service).begin(run)
        }.onFailure {
            execution.update(run.id, Status.ERROR, "Não foi possível iniciar a consulta ao Bookker")
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ParkingScreen() {
        var config by remember { mutableStateOf(store.load()) }
        var saved by remember { mutableStateOf(config) }
        var following by rememberSaveable { mutableStateOf(false) }
        var demo by rememberSaveable { mutableStateOf(false) }
        var demoResult by rememberSaveable { mutableStateOf(Status.EXISTING) }
        var note by remember { mutableStateOf("") }
        val run by execution.state.collectAsState()
        val running = run?.status?.terminal == false
        BackHandler(following) { following = false }

        Scaffold(topBar = {
            TopAppBar(
                title = { Text(if (following) "Acompanhamento" else "Parking Scheduler") },
                navigationIcon = {
                    if (following) TextButton(onClick = { following = false }) { Text("Voltar") }
                },
            )
        }) { padding ->
            Column(
                Modifier.padding(padding).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val current = run
                if (following && current != null) {
                    Tracking(current)
                } else {
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Consulta de estacionamento", style = MaterialTheme.typography.titleLarge)
                            Text("Fase 1 · consulta manual no Bookker")
                            Text("A criação de reservas e o agendamento automático estarão disponíveis em fases futuras.")
                            Text("Consulta real ${if (saved.enabled) "ativada" else "desativada"}")
                        }
                    }

                    Text("Configuração", style = MaterialTheme.typography.titleLarge)
                    Choice("Edifício", config.building.ifBlank { "Nenhum edifício selecionado" },
                        config.buildings, { it }) { config = config.copy(building = it) }
                    var newBuilding by rememberSaveable { mutableStateOf("") }
                    OutlinedTextField(
                        value = newBuilding,
                        onValueChange = { newBuilding = it },
                        label = { Text("Nome exato do edifício") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val changed = config.addBuilding(newBuilding)
                            note = if (changed == config) "Informe um nome novo para o edifício." else ""
                            if (changed != config) newBuilding = ""
                            config = changed
                        }, enabled = newBuilding.isNotBlank()) { Text("Adicionar") }
                        TextButton(onClick = { config = config.removeBuilding(config.building) },
                            enabled = config.building.isNotBlank()) { Text("Remover selecionado") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeButton("Inicial", config.start) { config = config.copy(start = it) }
                        TimeButton("Limite", config.end) { config = config.copy(end = it) }
                    }
                    Text("Segunda a sexta-feira · antecedência fixa de 14 dias")
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Ativar consulta real", Modifier.weight(1f))
                        Switch(checked = config.enabled, onCheckedChange = { config = config.copy(enabled = it) })
                    }

                    Text("Bookker e permissões", style = MaterialTheme.typography.titleMedium)
                    Choice("Aplicativo Bookker", config.bookker.ifBlank { "Confirmar aplicativo instalado" },
                        candidates, { "${it.label} · ${it.packageName}" }) { config = config.copy(bookker = it.packageName) }
                    if (candidates.isEmpty()) Text("Nenhum aplicativo com nome Bookker está visível neste perfil Android.")
                    Text(if (online) "Internet disponível" else "Internet indisponível")
                    Text(if (permitted) "Serviço de acessibilidade conectado" else "Serviço de acessibilidade indisponível")
                    OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Configurar acessibilidade")
                    }
                    TextButton(onClick = { refreshDevice() }) { Text("Atualizar diagnóstico") }
                    Button(onClick = {
                        when {
                            !validHours(config.start, config.end) ->
                                note = "O horário limite deve ser posterior ao inicial."
                            else -> {
                                store.save(config)
                                saved = config
                                note = "Configuração salva no dispositivo."
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Salvar configuração") }
                    if (note.isNotEmpty()) Text(note)

                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Modo demonstração", Modifier.weight(1f))
                        Switch(checked = demo, onCheckedChange = { demo = it })
                    }
                    if (demo) {
                        Text("Simulação local, sem abrir o Bookker.")
                        Choice("Resultado simulado", demoResult.label,
                            listOf(Status.EXISTING, Status.NOT_FOUND, Status.INDETERMINATE),
                            { it.label }) { demoResult = it }
                    }
                    Button(onClick = {
                        following = true
                        runNow(saved, demo, demoResult)
                    }, enabled = !running && (demo || saved.enabled), modifier = Modifier.fillMaxWidth()) {
                        Text(if (demo) "Executar demonstração" else "Executar agora")
                    }
                    if (config != saved) Text("Salve as alterações antes de usá-las numa execução.")
                    if (current != null) TextButton(onClick = { following = true }) { Text("Ver acompanhamento") }
                    Text("Última execução · $last")
                    Text("Próxima execução · agendamento indisponível")
                }
            }
        }
    }

    @Composable
    private fun Tracking(run: Run) {
        if (run.demo) Text("Modo demonstração", color = MaterialTheme.colorScheme.primary)
        Text(run.status.label, style = MaterialTheme.typography.headlineSmall)
        Text("Edifício · ${run.config.building.ifBlank { "Não configurado" }}")
        Text("Data alvo · ${run.target.format(dateDisplay)}")
        Text("Execução · ${run.at.format(dateTimeDisplay)}")
        if (!run.status.terminal) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text("Etapas e resultado", style = MaterialTheme.typography.titleMedium)
        run.steps.forEach { Text("• $it") }
        if (!run.status.terminal) OutlinedButton(onClick = execution::cancel) { Text("Cancelar execução") }
        if (run.status == Status.INDETERMINATE && !run.demo) {
            Text("A tela não forneceu evidência suficiente. Confira a data manualmente em Minhas reservas.")
        }
    }

    @Composable
    private fun TimeButton(label: String, value: String, onPick: (String) -> Unit) {
        OutlinedButton(onClick = {
            val time = LocalTime.parse(value)
            TimePickerDialog(this, { _, hour, minute ->
                onPick(String.format(Locale.ROOT, "%02d:%02d", hour, minute))
            }, time.hour, time.minute, true).show()
        }) { Text("$label · $value") }
    }
}

@Composable
private fun <T> Choice(label: String, value: String, options: List<T>, display: (T) -> String, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { expanded = true }, enabled = options.isNotEmpty()) { Text(value) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { item ->
                DropdownMenuItem(text = { Text(display(item)) }, onClick = {
                    expanded = false
                    select(item)
                })
            }
        }
    }
}
