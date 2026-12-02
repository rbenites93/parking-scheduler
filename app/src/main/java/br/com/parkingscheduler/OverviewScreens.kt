package br.com.parkingscheduler

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val longDate = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale.forLanguageTag("pt-BR"))

@Composable
internal fun Dashboard(
    config: Config,
    demo: Boolean,
    online: Boolean,
    permitted: Boolean,
    today: LocalDate,
    running: Boolean,
    latest: HistoryEntry?,
    legacy: String?,
    scenario: DemoScenario,
    onScenario: (DemoScenario) -> Unit,
    runNow: () -> Unit,
    openLatest: (HistoryEntry) -> Unit,
    openConfig: () -> Unit,
) {
    Text("Parking Scheduler", style = MaterialTheme.typography.headlineMedium)
    Text("Seu estacionamento, sem complicação.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    val target = targetDate(today)
    Card(colors = CardDefaults.cardColors(containerColor = Navy, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (demo) "Modo demonstração" else "Integração Bookker", color = Color(0xFFFFB775),
                style = MaterialTheme.typography.labelLarge)
            Text("Próxima data alvo", style = MaterialTheme.typography.titleMedium)
            Text(target.format(dateDisplay), style = MaterialTheme.typography.displaySmall)
            Text(target.format(longDate), color = Color(0xFFD6E5F7))
        }
    }
    if (demo) Panel {
        MenuChoice("Cenário de demonstração", scenarioTitle(scenario), DemoScenario.entries, ::scenarioTitle, onScenario)
        if (scenario.future) Text("Simulação de uma funcionalidade de fase futura.")
    }

    FullButton(if (running) "Ver andamento" else "Executar agora", enabled = running || demo || config.enabled,
        accent = true, onClick = runNow)
    Panel {
        Text("Status da automação", style = MaterialTheme.typography.titleLarge)
        Text(when {
            running -> "Consulta em andamento"
            demo -> "Todas as consultas são simuladas"
            config.enabled -> "Consulta manual ativada"
            else -> "Consulta real desativada"
        })
        Text("Agendamento automático ainda indisponível.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
        Text("Edifício", style = MaterialTheme.typography.labelLarge)
        Text(config.building.ifBlank { "Não configurado" })
        Text("Segunda a sexta-feira · ${config.start.replace(':', 'h')} a ${config.end.replace(':', 'h')}")
        if (!demo) {
            Text(if (permitted) "Acessibilidade conectada" else "Acessibilidade indisponível")
            Text(if (online) "Internet disponível" else "Internet indisponível")
        }
        TextButton(onClick = openConfig) { Text("Abrir configuração") }
    }

    Panel {
        Text("Última execução", style = MaterialTheme.typography.titleLarge)
        if (latest != null) {
            ResultHeading(latest.result)
            Text("${modeLabel(latest.demo)} · ${latest.at.format(dateTimeDisplay)}")
            TextButton(onClick = { openLatest(latest) }) { Text("Consultar detalhes") }
        } else {
            Text(legacy ?: "Nenhuma execução registrada neste modo.")
        }
    }
}

private fun scenarioTitle(scenario: DemoScenario): String {
    val title = scenario.result.message().title
    return if (scenario.future) "$title · fase futura" else title
}

internal fun modeLabel(demo: Boolean) = if (demo) "Demo · simulado" else "Consulta real"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryScreen(history: List<HistoryEntry>, demo: Boolean, onOpen: (HistoryEntry) -> Unit, onClear: () -> Unit) {
    var showDemo by rememberSaveable { mutableStateOf(demo) }
    PageTitle("Histórico", "Até 30 execuções recentes armazenadas neste aparelho.")
    if (BookkerIntegration.available) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = showDemo, onClick = { showDemo = true }, label = { Text("Simulações") })
        FilterChip(selected = !showDemo, onClick = { showDemo = false }, label = { Text("Consultas reais") })
    }
    val entries = history.filter { it.demo == showDemo }
    if (entries.isEmpty()) Panel { Text("Nenhuma execução registrada neste modo.") }
    entries.forEach { entry ->
        Card(onClick = { onOpen(entry) }, modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ResultHeading(entry.result)
                Text(modeLabel(entry.demo), style = MaterialTheme.typography.labelLarge)
                Text("${entry.at.format(dateTimeDisplay)} · Alvo ${entry.target.format(dateDisplay)}")
                if (entry.building.isNotBlank()) Text(entry.building)
            }
        }
    }
    if (history.isNotEmpty()) TextButton(onClick = onClear) { Text("Limpar histórico") }
}

@Composable
internal fun ResultHeading(message: ResultMessage) {
    val icon = when (message.tone) {
        Tone.SUCCESS -> R.drawable.ic_check
        Tone.ATTENTION -> R.drawable.ic_attention
        Tone.ERROR -> R.drawable.ic_error
        Tone.NEUTRAL -> R.drawable.ic_history
    }
    val color = when (message.tone) {
        Tone.SUCCESS -> Green
        Tone.ATTENTION -> Amber
        Tone.ERROR -> Red
        Tone.NEUTRAL -> Slate
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CompositionLocalProvider(LocalContentColor provides color) { AppIcon(icon) }
        Text(message.title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun HelpScreen(demo: Boolean) {
    PageTitle("Ajuda", "Como consultar seu estacionamento.")
    Panel {
        Text("Sobre o aplicativo", style = MaterialTheme.typography.titleMedium)
        Text("Parking Scheduler · ${BuildConfig.VERSION_NAME}")
        Text("Variante · ${if (BuildConfig.FLAVOR == "demo") "Demo" else "Bookker"}")
        Text("Build · ${BuildConfig.BUILD_COMMIT.take(8)} · código ${BuildConfig.VERSION_CODE}")
        Text("Compilado em ${BuildConfig.BUILD_DATE_UTC} (UTC)")
        Text(if (BuildConfig.FLAVOR == "demo") "Consultas simuladas e histórico local."
            else "Consultas manuais autorizadas no Bookker, simulação e histórico local.")
    }
    Panel {
        Text("Como começo?", style = MaterialTheme.typography.titleMedium)
        Text("Cadastre o edifício em Configuração, salve e volte ao Início para executar uma consulta.")
    }
    Panel {
        Text("Qual é a data consultada?", style = MaterialTheme.typography.titleMedium)
        Text("A data alvo é o dia da execução mais 14 dias corridos. Os horários salvos servem para o futuro agendamento.")
    }
    Panel {
        Text("O que muda na Demo?", style = MaterialTheme.typography.titleMedium)
        Text("A Demo usa respostas simuladas. Recentes e detalhes são identificados pelo tipo de execução.")
    }
    Panel {
        Text("Como funciona a integração real?", style = MaterialTheme.typography.titleMedium)
        Text("A consulta real depende de sessão aberta no Bookker, conexão, permissão de acessibilidade e autorização da empresa.")
        if (demo) Text("A edição Demo funciona de forma independente.")
    }
}

@Composable
internal fun WelcomeDialog(demo: Boolean, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Bem-vindo ao Parking Scheduler") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Cadastre seu edifício em Configuração e toque em Executar agora no Início.")
                Text("Cada consulta busca uma data 14 dias corridos à frente.")
                Text(if (demo) "Neste app, todas as consultas são simuladas."
                    else "Use a Demo para simular. A consulta real exige permissão no aparelho e autorização da empresa.")
                if (demo) Text("A integração real depende de permissões e autorização corporativa.")
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Começar") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Pular") } },
    )
}
