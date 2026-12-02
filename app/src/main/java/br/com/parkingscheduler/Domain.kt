package br.com.parkingscheduler

import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

const val DAYS_AHEAD = 14L
fun targetDate(today: LocalDate): LocalDate = today.plusDays(DAYS_AHEAD)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)
fun validHours(start: String, end: String): Boolean = runCatching {
    LocalTime.parse(start, timeFormat).isBefore(LocalTime.parse(end, timeFormat))
}.getOrDefault(false)

data class Config(
    val buildings: List<String> = emptyList(),
    val building: String = "",
    val start: String = "06:30",
    val end: String = "07:00",
    val enabled: Boolean = false,
    val bookker: String = "",
) {
    fun addBuilding(name: String): Config {
        val cleaned = name.trim()
        if (cleaned.isBlank() || cleaned.lines().size != 1 || buildings.any { it.equals(cleaned, ignoreCase = true) }) return this
        return copy(buildings = buildings + cleaned, building = cleaned)
    }

    fun removeBuilding(name: String): Config {
        val remaining = buildings - name
        return copy(buildings = remaining, building = if (building == name) remaining.firstOrNull().orEmpty() else building)
    }
}

interface LocalValues {
    fun read(key: String): String?
    fun write(values: Map<String, String>)
}

class ConfigStore(private val values: LocalValues) {
    fun load(): Config {
        val buildings = values.read("buildings").orEmpty().lines().filter(String::isNotBlank)
        return Config(
            buildings = buildings,
            building = values.read("building")?.takeIf { it in buildings }.orEmpty(),
            start = values.read("start") ?: "06:30",
            end = values.read("end") ?: "07:00",
            enabled = values.read("enabled") == "true",
            bookker = values.read("bookker").orEmpty(),
        )
    }

    fun save(config: Config) = values.write(
        mapOf(
            "buildings" to config.buildings.joinToString("\n"),
            "building" to config.building,
            "start" to config.start,
            "end" to config.end,
            "enabled" to config.enabled.toString(),
            "bookker" to config.bookker,
        ),
    )
}

enum class Status(val label: String, val terminal: Boolean = false) {
    WAITING("Aguardando execução"),
    CHECKING_INTERNET("Verificando internet"),
    OPENING("Abrindo Bookker"),
    QUERYING("Consultando reservas"),
    EXISTING("Reserva existente", true),
    NOT_FOUND("Reserva não encontrada", true),
    INDETERMINATE("Consulta indeterminada", true),
    SELECTING_BUILDING("Selecionando edifício"),
    SELECTING_DATE("Selecionando data"),
    BOOKING("Realizando reserva"),
    VERIFYING("Validando reserva"),
    CONFIRMED("Reserva confirmada", true),
    OFFLINE("Sem internet", true),
    SESSION_EXPIRED("Sessão expirada", true),
    NO_PERMISSION("Permissão indisponível", true),
    DATE_UNAVAILABLE("Data não liberada", true),
    NO_SPOTS("Sem vagas", true),
    CONFIRMATION_FAILED("Falha na confirmação", true),
    DEVICE_LOCKED("Dispositivo bloqueado", true),
    BUILDING_NOT_FOUND("Edifício não encontrado", true),
    INVALID_ALLOCATION("Andar ou turno inválido", true),
    VEHICLE_UNAVAILABLE("Veículo indisponível", true),
    TEMPORARY_FAILURE("Falha temporária", true),
    DATE_MISMATCH("Divergência na data", true),
    BUILDING_MISMATCH("Divergência no edifício", true),
    DATE_DISABLED("Data desabilitada", true),
    DATA_MISMATCH("Dados da reserva divergentes", true),
    UNKNOWN_STATE("Estado desconhecido", true),
    CANCELLED("Execução cancelada", true),
    ERROR("Erro", true),
}

fun prerequisiteFailure(online: Boolean, permission: Boolean): Status? = when {
    !online -> Status.OFFLINE
    !permission -> Status.NO_PERMISSION
    else -> null
}

internal fun normalized(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").trim().lowercase(Locale.ROOT)

internal data class ReservationRow(val labels: List<String>)
internal data class ReservationsScreen(
    val myReservationsConfirmed: Boolean,
    val next30DaysConfirmed: Boolean,
    val busy: Boolean,
    val labels: List<String>,
    val rows: List<ReservationRow>,
)

internal const val EMPTY_MESSAGE = "Voce ainda nao possui reservas para o periodo selecionado."
private val datePattern = Regex("""(?<![\d/])\d{1,2}/\d{1,2}/\d{4}(?![\d/])""")
private val dateFormat = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT)

internal fun classify(screen: ReservationsScreen, target: LocalDate): Status {
    if (!screen.myReservationsConfirmed || !screen.next30DaysConfirmed || screen.busy) {
        return Status.INDETERMINATE
    }
    val matching = screen.rows.any { row ->
        row.labels.any { normalized(it) == "estacionamento" } &&
            row.labels.flatMap { datePattern.findAll(it).map { date -> date.value }.toList() }
                .distinct().singleOrNull()?.let { runCatching { LocalDate.parse(it, dateFormat) }.getOrNull() } == target
    }
    val explicitlyEmpty = screen.labels.any { normalized(it) == normalized(EMPTY_MESSAGE) }
    val conflictingContent = screen.labels.any {
        normalized(it) == "estacionamento" || datePattern.containsMatchIn(it)
    }
    return when {
        matching && !explicitlyEmpty -> Status.EXISTING
        explicitlyEmpty && screen.rows.isEmpty() && !conflictingContent -> Status.NOT_FOUND
        else -> Status.INDETERMINATE
    }
}
