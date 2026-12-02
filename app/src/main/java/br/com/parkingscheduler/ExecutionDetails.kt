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
        if (entry.demo) Text("Ambiente simulado · nenhuma reserva real")
        if (finished) {
            ResultHeading(entry.result)
            Text(entry.result.description)
            entry.result.detail?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        } else {
            Text(run?.reservationStage?.label ?: entry.status.label, style = MaterialTheme.typography.headlineSmall)
            if (entry.demo) {
                val completed = entry.steps.count { it in reservationLabels }
                LinearProgressIndicator(
                    progress = { (completed.toFloat() / standardReservationStages.size).coerceAtMost(1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("$completed etapas concluídas")
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
    Panel {
        Text("Data alvo · ${entry.target.format(dateDisplay)}")
        Text("Edifício · ${entry.building.ifBlank { "Não configurado" }}")
        Text("Início · ${entry.at.format(dateTimeDisplay)}")
        val duration = entry.durationMillis ?: elapsed.takeIf { !finished }
        duration?.let { Text("Duração · ${durationText(it)}") }
    }
    if (!finished) OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancelar execução") }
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
            } else if (!entry.demo) {
                TimelineStep(step, "Em andamento", R.drawable.ic_history, Blue)
            } else {
                TimelineStep(step, "Concluída", R.drawable.ic_check, Green)
            }
        }
        if (entry.demo && (run != null || entry.steps.any { it in reservationLabels })) {
            val visiblePlan = standardReservationStages.map {
                when {
                    it == ReservationStage.CHECK && (run?.reservationStage == ReservationStage.RECONCILE ||
                        ReservationStage.RECONCILE.label in entry.steps) -> ReservationStage.RECONCILE
                    it == ReservationStage.ACKNOWLEDGEMENT && (run?.reservationStage == ReservationStage.ACKNOWLEDGEMENT_MISSING ||
                        ReservationStage.ACKNOWLEDGEMENT_MISSING.label in entry.steps) -> ReservationStage.ACKNOWLEDGEMENT_MISSING
                    else -> it
                }
            }
            visiblePlan.filter { it.label !in entry.steps }.forEach { stage ->
                val active = !finished && stage == run?.reservationStage
                val state = when {
                    active -> "Em andamento"
                    finished -> "Não executada ou não concluída"
                    else -> "Pendente"
                }
                TimelineStep(stage.label, state, if (active) R.drawable.ic_history else R.drawable.ic_pending,
                    if (active) Blue else Slate)
            }
        } else if (!finished && run != null) {
            realStages.drop(realStages.indexOf(run.status) + 1).forEach { status ->
                TimelineStep(status.label, "Pendente", R.drawable.ic_pending, Slate)
            }
        }
    }
    if (finished) {
        FullButton("Voltar para o início", onClick = onHome)
        OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) { Text("Copiar resumo da execução") }
    }
}

private val realStages = listOf(Status.CHECKING_INTERNET, Status.OPENING, Status.QUERYING)
private val reservationLabels = ReservationStage.entries.map { it.label }.toSet()
private val standardReservationStages = ReservationStage.entries.filter {
    it !in setOf(ReservationStage.RECONCILE, ReservationStage.ACKNOWLEDGEMENT_MISSING)
}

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
