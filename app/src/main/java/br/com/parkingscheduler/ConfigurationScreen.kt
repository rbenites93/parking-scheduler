package br.com.parkingscheduler

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Configuration(
    config: Config,
    saved: Config,
    useDemo: Boolean,
    candidates: List<BookkerApp>,
    online: Boolean,
    permitted: Boolean,
    onChange: (Config) -> Unit,
    onDemo: (Boolean) -> Unit,
    onSettings: () -> Unit,
    refresh: () -> Unit,
    onSave: () -> Unit,
) {
    var building by rememberSaveable { mutableStateOf("") }
    var buildingError by rememberSaveable { mutableStateOf(false) }
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    fun addBuilding() {
        val changed = config.addBuilding(building)
        buildingError = changed == config
        if (!buildingError) {
            onChange(changed)
            building = ""
        }
    }
    PageTitle("Configuração", "Edifício e horários ficam neste aparelho.")
    Panel {
        Text("Edifício de preferência", style = MaterialTheme.typography.titleLarge)
        MenuChoice("Edifícios cadastrados", config.building.ifBlank { "Nenhum selecionado" },
            config.buildings, { it }) { onChange(config.copy(building = it)) }
        OutlinedTextField(
            value = building, onValueChange = { building = it; buildingError = false },
            label = { Text("Nome exato do edifício") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            isError = buildingError,
            supportingText = if (buildingError) { { Text("Informe um nome de edifício diferente dos cadastrados.") } } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (building.isNotBlank()) addBuilding() }),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = building.isNotBlank(), onClick = ::addBuilding) { Text("Adicionar") }
            TextButton(enabled = config.building.isNotBlank(), onClick = { remove = config.building }) { Text("Remover selecionado") }
        }
    }
    Panel {
        Text("Horários", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeButton("Inicial", config.start) { onChange(config.copy(start = it)) }
            TimeButton("Limite", config.end) { onChange(config.copy(end = it)) }
        }
        Text("Segunda a sexta-feira · antecedência fixa de 14 dias")
        Text("Agendamento automático ainda indisponível.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!validHours(config.start, config.end)) {
            Text("O horário limite deve ser posterior ao horário inicial.", color = MaterialTheme.colorScheme.error)
        }
    }
    if (BookkerIntegration.available) Panel {
        Text("Bookker e permissões", style = MaterialTheme.typography.titleLarge)
        Text("Durante a consulta manual, o serviço lê a tela e toca apenas nos controles de consulta do Bookker que você confirmar. As informações da tela ficam no aparelho. Para autorizar, escolha o app e salve com a consulta real ativada.")
        MenuChoice("Aplicativo Bookker", config.bookker.ifBlank { "Confirmar aplicativo instalado" }, candidates,
            { "${it.label} · ${it.packageName}" }) { onChange(config.copy(bookker = it.packageName)) }
        if (candidates.isEmpty()) Text("Nenhum aplicativo Bookker está visível neste perfil Android.")
        Text(if (online) "Internet disponível" else "Internet indisponível")
        Text(if (permitted) "Serviço de acessibilidade conectado" else "Serviço de acessibilidade indisponível")
        OutlinedButton(onClick = onSettings) { Text("Configurar acessibilidade") }
        TextButton(onClick = refresh) { Text("Atualizar diagnóstico") }
        Toggle("Ativar consulta real", config.enabled) { onChange(config.copy(enabled = it)) }
        Toggle("Usar modo demonstração", useDemo, onDemo)
    }
    FullButton("Salvar configuração", accent = true, onClick = onSave)
    if (config != saved) Text("Salve para usar as alterações na próxima consulta.")
    remove?.let { name ->
        ConfirmDialog("Remover edifício?", "O edifício $name será removido da lista ao salvar.", "Remover",
            { remove = null }) {
            onChange(config.removeBuilding(name))
            remove = null
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f))
        Switch(checked, change, modifier = Modifier)
    }
}

@Composable
private fun TimeButton(label: String, value: String, onPick: (String) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        val time = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.MIDNIGHT)
        TimePickerDialog(context, { _, hour, minute ->
            onPick(String.format(Locale.ROOT, "%02d:%02d", hour, minute))
        }, time.hour, time.minute, true).apply { setTitle("Horário ${label.lowercase()}") }.show()
    }) { Text("$label · ${value.replace(':', 'h')}") }
}

@Composable
internal fun <T> MenuChoice(label: String, value: String, options: List<T>, display: (T) -> String, select: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { expanded = true }, enabled = options.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text(value)
        }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { item ->
                DropdownMenuItem(text = { Text(display(item)) }, onClick = {
                    expanded = false
                    select(item)
                })
            }
        }
    }
}

@Composable
internal fun ConfirmDialog(title: String, body: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
