package br.com.parkingscheduler

import java.time.LocalDate
import java.time.YearMonth

internal enum class DemoScenario(val title: String) {
    CONFIRMED("Reserva criada e validada"),
    EXISTING("Reserva já existente"),
    NO_SPOTS("Nenhuma vaga disponível"),
    DATE_UNAVAILABLE("Data ainda não liberada"),
    OFFLINE("Sem conexão"),
    SESSION_EXPIRED("Sessão expirada"),
    BUILDING_NOT_FOUND("Edifício não encontrado"),
    INVALID_ALLOCATION("Andar inválido"),
    VEHICLE_UNAVAILABLE("Veículo indisponível"),
    INDETERMINATE("Consulta indeterminada"),
    CONFIRMATION_FAILED("Mensagem de sucesso sem reserva na lista"),
    TEMPORARY_FAILURE("Falha temporária"),
    CANCELLED("Execução cancelada"),
    DATE_MISMATCH("Divergência na data"),
    BUILDING_MISMATCH("Divergência no edifício"),
    DATE_DISABLED("Data desabilitada"),
    NO_PERMISSION("Sem permissão"),
    DEVICE_LOCKED("Dispositivo bloqueado"),
}

/** Independent, fictitious dataset for each Demo run. No Android or Bookker bridge. */
internal class SimulatedBookker(
    private val scenario: DemoScenario,
    today: LocalDate,
    private val configuredBuilding: String,
) : ReservationPort {
    private val target = targetDate(today)
    private val car = RegisteredVehicle("fixture-car", VehicleKind.CAR)
    private val permitted = Allocation("Andar fictício 1", "Turno fictício A")
    private val records = mutableListOf(ReservationRecord(ResourceKind.ROOM, target, "Edifício fictício"))
    private var screen: ReservationScreen? = null
    private val initialMonth = YearMonth.from(today)
    private var month = initialMonth
    private var submittedThisRun = false
    private var calendar = false
    private var selectedBuilding: String? = null
    private var savedBuilding: String? = null
    private var selectedDate: LocalDate? = null
    private var savedDate: LocalDate? = null
    internal var submissions = 0
        private set

    init {
        if (scenario == DemoScenario.EXISTING) {
            records += ReservationRecord(ResourceKind.PARKING, target, "Outro edifício fictício")
        }
    }

    override suspend fun connected() = scenario != DemoScenario.OFFLINE

    override suspend fun open(screen: ReservationScreen) {
        when (screen) {
            ReservationScreen.BOOKKER -> {
                submittedThisRun = false
                month = initialMonth
                calendar = false
                selectedBuilding = null
                savedBuilding = null
                selectedDate = null
                savedDate = null
                when (scenario) {
                    DemoScenario.SESSION_EXPIRED -> throw ReservationIssue(Status.SESSION_EXPIRED)
                    DemoScenario.NO_PERMISSION -> throw ReservationIssue(Status.NO_PERMISSION)
                    DemoScenario.DEVICE_LOCKED -> throw ReservationIssue(Status.DEVICE_LOCKED)
                    else -> Unit
                }
            }
            ReservationScreen.RESERVATIONS ->
                requireState(this.screen == ReservationScreen.BOOKKER || this.screen == ReservationScreen.PARKING && submittedThisRun)
            ReservationScreen.MINE -> requireState(this.screen == ReservationScreen.RESERVATIONS)
            ReservationScreen.NEXT_30_DAYS -> requireState(this.screen == ReservationScreen.MINE)
            ReservationScreen.HOME -> requireState(this.screen == ReservationScreen.NEXT_30_DAYS && !submittedThisRun)
            ReservationScreen.PARKING -> requireState(this.screen == ReservationScreen.HOME)
        }
        this.screen = screen
    }

    override suspend fun listReservations(): ReservationListing {
        requireState(screen == ReservationScreen.NEXT_30_DAYS)
        if (scenario == DemoScenario.TEMPORARY_FAILURE) throw ReservationIssue(Status.TEMPORARY_FAILURE)
        return ReservationListing(scenario != DemoScenario.INDETERMINATE, records.toList())
    }

    override suspend fun registeredVehicle(): RegisteredVehicle? {
        requireState(screen == ReservationScreen.PARKING)
        if (scenario == DemoScenario.CANCELLED) throw ReservationIssue(Status.CANCELLED)
        return car.takeUnless { scenario == DemoScenario.VEHICLE_UNAVAILABLE }
    }

    override suspend fun selectBuilding(name: String): String? {
        requireState(screen == ReservationScreen.PARKING)
        selectedBuilding = when {
            name != configuredBuilding || scenario == DemoScenario.BUILDING_NOT_FOUND -> null
            scenario == DemoScenario.BUILDING_MISMATCH -> "$name (alternativo fictício)"
            else -> configuredBuilding
        }
        return selectedBuilding
    }

    override suspend fun saveBuilding(): String? {
        requireState(screen == ReservationScreen.PARKING && selectedBuilding != null)
        savedBuilding = selectedBuilding
        return savedBuilding
    }

    override suspend fun offer(): ParkingOffer {
        requireState(screen == ReservationScreen.PARKING && savedBuilding != null)
        if (scenario == DemoScenario.NO_SPOTS) throw ReservationIssue(Status.NO_SPOTS)
        val selected = if (scenario == DemoScenario.INVALID_ALLOCATION) permitted.copy(floor = "Andar fictício inválido") else permitted
        return ParkingOffer(selected, setOf(permitted))
    }

    override suspend fun openCalendar(): YearMonth {
        requireState(screen == ReservationScreen.PARKING && savedBuilding != null)
        calendar = true
        return month
    }

    override suspend fun changeMonth(forward: Boolean): YearMonth {
        requireState(calendar)
        month = month.plusMonths(if (forward) 1 else -1)
        return month
    }

    override suspend fun availability(date: LocalDate): DayAvailability {
        requireState(calendar && YearMonth.from(date) == month)
        return when (scenario) {
            DemoScenario.DATE_UNAVAILABLE -> DayAvailability.NOT_OPEN
            DemoScenario.DATE_DISABLED -> DayAvailability.DISABLED
            else -> DayAvailability.ENABLED
        }
    }

    override suspend fun selectDate(date: LocalDate): LocalDate? {
        requireState(calendar && YearMonth.from(date) == month && availability(date) == DayAvailability.ENABLED)
        selectedDate = if (scenario == DemoScenario.DATE_MISMATCH) date.plusDays(1) else date
        return selectedDate
    }

    override suspend fun saveDate(): LocalDate? {
        requireState(calendar && selectedDate != null)
        calendar = false
        savedDate = selectedDate
        return savedDate
    }

    override suspend fun review(): BookingDraft {
        requireState(screen == ReservationScreen.PARKING && !calendar && savedDate != null)
        return BookingDraft(car, savedBuilding, permitted, savedDate)
    }

    override suspend fun submit(expected: BookingDraft): BookingReply {
        requireState(review() == expected && expected.building == configuredBuilding && expected.date == target)
        requireState(records.none { it.kind == ResourceKind.PARKING && it.date == target })
        submittedThisRun = true
        submissions++
        if (scenario != DemoScenario.CONFIRMATION_FAILED) {
            records += ReservationRecord(ResourceKind.PARKING, target, configuredBuilding)
        }
        return BookingReply.SUCCESS_MESSAGE
    }

    private fun requireState(valid: Boolean) {
        if (!valid) throw ReservationIssue(Status.UNKNOWN_STATE)
    }
}
