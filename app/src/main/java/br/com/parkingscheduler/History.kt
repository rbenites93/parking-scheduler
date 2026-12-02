package br.com.parkingscheduler

import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Base64

internal data class HistoryEntry(
    val at: LocalDateTime,
    val target: LocalDate,
    val building: String,
    val demo: Boolean,
    val status: Status,
    val durationMillis: Long?,
    val steps: List<String>,
) {
    val key get() = "$at|$demo"
    val result get() = status.message(building, target)
    fun summary() = buildString {
        appendLine(if (demo) "Simulação Demo" else "Consulta Bookker")
        appendLine(result.title)
        appendLine("Execução: ${at.format(dateTimeDisplay)}")
        appendLine("Data alvo: ${target.format(dateDisplay)}")
        appendLine("Edifício: ${building.ifBlank { "Não configurado" }}")
        durationMillis?.let { appendLine("Duração: ${durationText(it)}") }
        append(steps.joinToString("\n") { "• $it" })
    }

    companion object {
        fun from(run: Run) = HistoryEntry(run.at, run.target, run.config.building, run.demo,
            run.status, run.durationMillis, run.steps)
    }
}

internal fun durationText(ms: Long): String {
    val seconds = ms / 1_000
    return when {
        seconds == 0L -> "Menos de 1 s"
        seconds < 60 -> "$seconds s"
        else -> "${seconds / 60} min ${seconds % 60} s"
    }
}

internal class HistoryStore(private val values: LocalValues) {
    fun load(): List<HistoryEntry> = values.read("history_v1").orEmpty().lineSequence()
        .filter(String::isNotEmpty).mapNotNull(::decode).sortedByDescending { it.at }.take(30).toList()

    fun record(entry: HistoryEntry) {
        require(entry.status.terminal)
        val updated = (listOf(entry) + load()).sortedByDescending { it.at }.take(30)
        values.write(mapOf("history_v1" to updated.joinToString("\n", transform = ::encode)))
    }

    fun clear() = values.write(mapOf("history_v1" to "", "last" to ""))

    private fun encode(entry: HistoryEntry): String = listOf(
        entry.at.toString(), entry.target.toString(), pack(entry.building), entry.demo.toString(),
        entry.status.name, entry.durationMillis?.toString().orEmpty(),
        entry.steps.joinToString(",", transform = ::pack),
    ).joinToString("|")

    private fun decode(row: String): HistoryEntry? = runCatching {
        val fields = row.split('|')
        require(fields.size == 7)
        HistoryEntry(LocalDateTime.parse(fields[0]), LocalDate.parse(fields[1]), unpack(fields[2]),
            fields[3].toBooleanStrict(), Status.valueOf(fields[4]), fields[5].takeIf(String::isNotEmpty)?.toLong(),
            fields[6].split(',').map(::unpack)).also { require(it.status.terminal) }
    }.getOrNull()

    private fun pack(value: String) = Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
    private fun unpack(value: String) = Base64.getDecoder().decode(value).toString(Charsets.UTF_8)
}
