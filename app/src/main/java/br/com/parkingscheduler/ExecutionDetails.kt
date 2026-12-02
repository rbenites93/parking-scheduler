package br.com.parkingscheduler

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
internal fun ExecutionDetails(
    entry: HistoryEntry,
    run: Run?,
    scenario: DemoScenario?,
    onCopy: () -> Unit,
    onHome: () -> Unit,
    onCancel: () -> Unit,
) {
    val finished = entry.status.terminal
    var elapsed by remember(run?.id) { mutableLongStateOf(0L) }
    LaunchedEffect(run?.id, finished) {
        if (run != null && !finished) while (true) {
            elapsed = (System.nanoTime() / 1_000_000 - run.startedAtMillis).coerceAtLeast(0)
            delay(1000)
        }
    }
    Panel {
        Text(modeLabel(entry.demo), style = MaterialTheme.typography.labelLarge)
        if (entry.demo && (scenario?.future == true || entry.status in futureResults)) {
            Text("Simulação de funcionalidade de fase futura.")
        }
        if (finished) {
            ResultHeading(entry.result)
            Text(entry.result.description)
        } else {
            Text(entry.status.label, style = MaterialTheme.typography.headlineSmall)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    Panel {
        Text("Data alvo · ${entry.target.format(dateDisplay)}")
        Text("Edifício · ${entry.building.ifBlank { "Não configurado" }}")
        Text("Início · ${entry.at.format(dateTimeDisplay)}")
        val duration = entry.durationMillis ?: elapsed.takeIf { !finished }
        duration?.let { Text("Duração · ${durationText(it)}") }
    }
    Panel {
        Text("Linha do tempo", style = MaterialTheme.typography.titleLarge)
        entry.steps.forEachIndexed { index, step ->
            val last = index == entry.steps.lastIndex
            if (!last) {
                TimelineStep(step, "Concluída", R.drawable.ic_check, Green)
            } else if (finished) {
                val (icon, color) = when (entry.result.tone) {
                    Tone.SUCCESS -> R.drawable.ic_check to Green
                    Tone.ATTENTION -> R.drawable.ic_attention to Amber
                    Tone.ERROR -> R.drawable.ic_error to Red
                    Tone.NEUTRAL -> R.drawable.ic_history to Slate
                }
                TimelineStep(step, "Resultado", icon, color)
            } else {
                TimelineStep(step, "Em andamento", R.drawable.ic_history, Blue)
            }
        }
        if (!finished && run != null) {
            val planned = scenario?.states ?: realStages
            val currentIndex = planned.indexOf(run.status)
            planned.drop(currentIndex + 1).filterNot { it.terminal }.forEach { status ->
                val label = if (entry.demo && status == Status.OPENING) "Abertura simulada do Bookker" else status.label
                TimelineStep(label, "Pendente", R.drawable.ic_pending, Slate)
            }
        }
    }
    if (finished) {
        FullButton("Voltar para o início", onClick = onHome)
        OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) { Text("Copiar resumo da execução") }
    } else {
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancelar execução") }
    }
}

private val realStages = listOf(Status.CHECKING_INTERNET, Status.OPENING, Status.QUERYING)
private val futureResults = setOf(Status.CONFIRMED, Status.DATE_UNAVAILABLE, Status.NO_SPOTS, Status.CONFIRMATION_FAILED)

@Composable
private fun TimelineStep(label: String, state: String, icon: Int, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides color) { AppIcon(icon) }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(state, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
    }
}
