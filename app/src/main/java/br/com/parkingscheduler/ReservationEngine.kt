package br.com.parkingscheduler

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private val reservationZone = ZoneId.of("America/Sao_Paulo")
internal fun reservationNow(clock: Clock = Clock.systemUTC()): LocalDateTime =
    LocalDateTime.ofInstant(clock.instant(), reservationZone)

enum class ReservationStage(val label: String, val status: Status) {
    CONNECTION("Verificar conexão", Status.CHECKING_INTERNET),
    TARGET("Calcular D+14", Status.CHECKING_INTERNET),
    OPEN("Abrir Bookker simulado", Status.OPENING),
    RESERVATIONS("Acessar Reservas", Status.QUERYING),
    MINE("Selecionar Minhas reservas", Status.QUERYING),
    PERIOD("Selecionar Próximos 30 dias", Status.QUERYING),
    CHECK("Consultar estacionamento na data alvo", Status.QUERYING),
    RECONCILE("Reconciliar tentativa anterior", Status.QUERYING),
    HOME("Retornar ao início", Status.SELECTING_BUILDING),
    PARKING("Selecionar Estacionamento", Status.SELECTING_BUILDING),
    VEHICLE("Verificar veículo cadastrado e tipo carro", Status.SELECTING_BUILDING),
    BUILDING("Selecionar edifício configurado", Status.SELECTING_BUILDING),
    SAVE_BUILDING("Salvar e conferir o edifício", Status.SELECTING_BUILDING),
    ALLOCATION("Validar andar e turno permitidos", Status.SELECTING_BUILDING),
    CALENDAR("Abrir calendário e localizar mês e ano", Status.SELECTING_DATE),
    DATE("Selecionar exclusivamente D+14", Status.SELECTING_DATE),
    SAVE_DATE("Salvar e conferir a data", Status.SELECTING_DATE),
    REVIEW("Validar os dados completos da reserva", Status.BOOKING),
    SUBMIT("Acionar Reservar estacionamento", Status.BOOKING),
    ACKNOWLEDGEMENT("Mensagem de sucesso recebida no simulador", Status.BOOKING),
    ACKNOWLEDGEMENT_MISSING("Resposta de envio incerta", Status.BOOKING),
    RETURN_RESERVATIONS("Retornar a Reservas", Status.VERIFYING),
    RETURN_MINE("Reabrir Minhas reservas", Status.VERIFYING),
    RETURN_PERIOD("Selecionar novamente Próximos 30 dias", Status.VERIFYING),
    VERIFY("Confirmar na listagem final", Status.VERIFYING),
}

internal enum class RetryDisposition {
    SUCCESS, EXISTING, TEMPORARY, DATE_NOT_OPEN, DEFINITIVE, HUMAN_INTERVENTION, INDETERMINATE,
}

internal data class ReservationResult(val status: Status, val requiresReconciliation: Boolean) {
    val disposition: RetryDisposition get() = when {
        requiresReconciliation -> RetryDisposition.INDETERMINATE
        status == Status.CONFIRMED -> RetryDisposition.SUCCESS
        status == Status.EXISTING -> RetryDisposition.EXISTING
        status in setOf(Status.OFFLINE, Status.TEMPORARY_FAILURE, Status.NO_SPOTS) -> RetryDisposition.TEMPORARY
        status in setOf(Status.DATE_UNAVAILABLE, Status.DATE_DISABLED) -> RetryDisposition.DATE_NOT_OPEN
        status in setOf(Status.INDETERMINATE, Status.CONFIRMATION_FAILED, Status.UNKNOWN_STATE) -> RetryDisposition.INDETERMINATE
        status in setOf(Status.SESSION_EXPIRED, Status.NO_PERMISSION, Status.VEHICLE_UNAVAILABLE,
            Status.BUILDING_NOT_FOUND, Status.DEVICE_LOCKED) -> RetryDisposition.HUMAN_INTERVENTION
        else -> RetryDisposition.DEFINITIVE
    }
}

internal enum class ResourceKind { PARKING, ROOM, DESK }
internal data class ReservationRecord(val kind: ResourceKind, val date: LocalDate, val building: String)
internal data class ReservationListing(val complete: Boolean, val records: List<ReservationRecord>)
internal enum class VehicleKind { CAR, OTHER }
internal data class RegisteredVehicle(val reference: String, val kind: VehicleKind)
internal data class Allocation(val floor: String, val shift: String)
internal data class ParkingOffer(val selected: Allocation?, val allowed: Set<Allocation>)
internal enum class DayAvailability { ENABLED, NOT_OPEN, DISABLED }
internal data class BookingDraft(val vehicle: RegisteredVehicle?, val building: String?, val allocation: Allocation?, val date: LocalDate?)
internal enum class BookingReply { SUCCESS_MESSAGE, UNKNOWN }
internal enum class ReservationScreen { BOOKKER, RESERVATIONS, MINE, NEXT_30_DAYS, HOME, PARKING }

internal class ReservationIssue(val status: Status) : Exception() {
    init {
        require(status.terminal && status !in setOf(Status.CONFIRMED, Status.EXISTING, Status.NOT_FOUND))
    }
}

/** Operations return observed values. A future authorized adapter must prove every navigation and read. */
internal interface ReservationPort {
    suspend fun connected(): Boolean
    suspend fun open(screen: ReservationScreen)
    suspend fun listReservations(): ReservationListing
    suspend fun registeredVehicle(): RegisteredVehicle?
    suspend fun selectBuilding(name: String): String?
    suspend fun saveBuilding(): String?
    suspend fun offer(): ParkingOffer
    suspend fun openCalendar(): YearMonth
    suspend fun changeMonth(forward: Boolean): YearMonth
    suspend fun availability(date: LocalDate): DayAvailability
    suspend fun selectDate(date: LocalDate): LocalDate?
    suspend fun saveDate(): LocalDate?
    suspend fun review(): BookingDraft
    suspend fun submit(expected: BookingDraft): BookingReply
}

internal interface AttemptJournal {
    fun pending(date: LocalDate): Boolean
    fun mark(date: LocalDate)
    fun clear(date: LocalDate)
}

internal class PreferenceAttemptJournal(private val values: LocalValues) : AttemptJournal {
    private fun dates() = values.read("demo_pending_dates_v1").orEmpty().lineSequence()
        .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()

    override fun pending(date: LocalDate) = date in dates()
    override fun mark(date: LocalDate) = save(dates() + date)
    override fun clear(date: LocalDate) = save(dates() - date)
    private fun save(dates: Set<LocalDate>) =
        values.write(mapOf("demo_pending_dates_v1" to dates.sorted().joinToString("\n")))
}

internal class ReservationEngine(private val port: ReservationPort, private val journal: AttemptJournal) {
    suspend fun execute(
        today: LocalDate,
        building: String,
        onStage: suspend (ReservationStage, completed: Boolean) -> Boolean = { _, _ -> true },
    ): ReservationResult {
        val date by lazy { targetDate(today) }
        var submitted = false
        suspend fun <T> step(stage: ReservationStage, action: suspend () -> T): T {
            currentCoroutineContext().ensureActive()
            requireReservation(onStage(stage, false), Status.CANCELLED)
            currentCoroutineContext().ensureActive()
            val result = action()
            requireReservation(onStage(stage, true), Status.CANCELLED)
            return result
        }

        fun outcome(status: Status) = ReservationResult(status, journal.pending(date))
        return try {
            step(ReservationStage.CONNECTION) { requireReservation(port.connected(), Status.OFFLINE) }
            step(ReservationStage.TARGET) { date }
            step(ReservationStage.OPEN) { port.open(ReservationScreen.BOOKKER) }
            step(ReservationStage.RESERVATIONS) { port.open(ReservationScreen.RESERVATIONS) }
            step(ReservationStage.MINE) { port.open(ReservationScreen.MINE) }
            step(ReservationStage.PERIOD) { port.open(ReservationScreen.NEXT_30_DAYS) }
            val reconciling = journal.pending(date)
            val checkStage = if (reconciling) ReservationStage.RECONCILE else ReservationStage.CHECK
            val existing = step(checkStage) {
                val listing = port.listReservations()
                requireReservation(listing.complete, Status.INDETERMINATE)
                listing.records.any { it.kind == ResourceKind.PARKING && it.date == date }
            }
            if (reconciling) journal.clear(date)
            if (existing) return outcome(Status.EXISTING)

            step(ReservationStage.HOME) { port.open(ReservationScreen.HOME) }
            step(ReservationStage.PARKING) { port.open(ReservationScreen.PARKING) }
            val vehicle = step(ReservationStage.VEHICLE) {
                val registered = port.registeredVehicle()
                requireReservation(registered != null && registered.reference.isNotBlank() &&
                    registered.kind == VehicleKind.CAR, Status.VEHICLE_UNAVAILABLE)
                checkNotNull(registered)
            }
            step(ReservationStage.BUILDING) {
                requireReservation(building.isNotBlank(), Status.BUILDING_NOT_FOUND)
                val selected = port.selectBuilding(building)
                requireReservation(selected != null, Status.BUILDING_NOT_FOUND)
                requireReservation(selected == building, Status.BUILDING_MISMATCH)
            }
            step(ReservationStage.SAVE_BUILDING) {
                requireReservation(port.saveBuilding() == building, Status.BUILDING_MISMATCH)
            }
            val allocation = step(ReservationStage.ALLOCATION) {
                val offer = port.offer()
                val selected = offer.selected
                requireReservation(selected != null && selected.floor.isNotBlank() && selected.shift.isNotBlank() &&
                    selected in offer.allowed, Status.INVALID_ALLOCATION)
                checkNotNull(selected)
            }
            step(ReservationStage.CALENDAR) {
                locateMonth(YearMonth.from(date))
            }
            step(ReservationStage.DATE) {
                when (port.availability(date)) {
                    DayAvailability.NOT_OPEN -> throw ReservationIssue(Status.DATE_UNAVAILABLE)
                    DayAvailability.DISABLED -> throw ReservationIssue(Status.DATE_DISABLED)
                    DayAvailability.ENABLED -> Unit
                }
                requireReservation(port.selectDate(date) == date, Status.DATE_MISMATCH)
            }
            step(ReservationStage.SAVE_DATE) {
                requireReservation(port.saveDate() == date, Status.DATE_MISMATCH)
            }
            val draft = step(ReservationStage.REVIEW) {
                port.review().also {
                    requireReservation(it.building == building, Status.BUILDING_MISMATCH)
                    requireReservation(it.date == date, Status.DATE_MISMATCH)
                    requireReservation(it.vehicle == vehicle && it.allocation == allocation, Status.DATA_MISMATCH)
                }
            }
            val reply = step(ReservationStage.SUBMIT) {
                journal.mark(date)
                submitted = true
                try {
                    port.submit(draft)
                } catch (_: ReservationIssue) {
                    BookingReply.UNKNOWN
                }
            }
            // The acknowledgement is informational. A complete listing is the deciding evidence.
            val acknowledgement = if (reply == BookingReply.SUCCESS_MESSAGE) ReservationStage.ACKNOWLEDGEMENT
            else ReservationStage.ACKNOWLEDGEMENT_MISSING
            step(acknowledgement) { Unit }
            step(ReservationStage.RETURN_RESERVATIONS) { port.open(ReservationScreen.RESERVATIONS) }
            step(ReservationStage.RETURN_MINE) { port.open(ReservationScreen.MINE) }
            step(ReservationStage.RETURN_PERIOD) { port.open(ReservationScreen.NEXT_30_DAYS) }
            step(ReservationStage.VERIFY) {
                val listing = port.listReservations()
                requireReservation(listing.complete && listing.records.any {
                    it.kind == ResourceKind.PARKING && it.date == date && it.building == building
                }, Status.CONFIRMATION_FAILED)
                journal.clear(date)
            }
            outcome(Status.CONFIRMED)
        } catch (issue: ReservationIssue) {
            outcome(if (submitted && issue.status != Status.CANCELLED) Status.CONFIRMATION_FAILED else issue.status)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            outcome(if (submitted) Status.CONFIRMATION_FAILED else Status.UNKNOWN_STATE)
        }
    }

    private suspend fun locateMonth(target: YearMonth) {
        var visible = port.openCalendar()
        repeat(24) {
            if (visible == target) return
            val forward = visible.isBefore(target)
            val next = port.changeMonth(forward)
            requireReservation(next == visible.plusMonths(if (forward) 1 else -1), Status.UNKNOWN_STATE)
            visible = next
        }
        requireReservation(visible == target, Status.UNKNOWN_STATE)
    }
}

private fun requireReservation(valid: Boolean, status: Status) {
    if (!valid) throw ReservationIssue(status)
}
