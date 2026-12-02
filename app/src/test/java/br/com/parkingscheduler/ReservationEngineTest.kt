package br.com.parkingscheduler

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReservationEngineTest {
    private val today = LocalDate.parse("2026-12-22")
    private val target = today.plusDays(14)
    private val building = "Torre de teste"

    @Test fun successRequiresEntireFlowAndFreshListingAndThenPreventsDuplicate() = runBlocking {
        val port = fixture()
        val journal = Journal()
        val stages = mutableListOf<ReservationStage>()
        val engine = ReservationEngine(port, journal)
        val outcome = engine.execute(today, building) { stage, completed ->
            if (completed) stages.add(stage)
            true
        }
        assertEquals(ReservationResult(Status.CONFIRMED, false), outcome)
        assertEquals(1, port.submissions)
        assertEquals(ReservationStage.VERIFY, stages.last())
        assertTrue(stages.indexOf(ReservationStage.SAVE_DATE) < stages.indexOf(ReservationStage.SUBMIT))
        assertTrue(stages.indexOf(ReservationStage.ACKNOWLEDGEMENT) < stages.indexOf(ReservationStage.RETURN_MINE))
        assertTrue(stages.indexOf(ReservationStage.RETURN_PERIOD) < stages.indexOf(ReservationStage.VERIFY))
        assertFalse(journal.pending(target))
        assertEquals(Status.EXISTING, engine.execute(today, building).status)
        assertEquals(1, port.submissions)
    }

    @Test fun existingParkingInAnotherBuildingPreventsSubmission() = runBlocking {
        val port = fixture(DemoScenario.EXISTING)
        assertEquals(Status.EXISTING, ReservationEngine(port, Journal()).execute(today, building).status)
        assertEquals(0, port.submissions)
    }

    @Test fun inconclusiveOrUnreadableListingIsNeverTreatedAsEmpty() = runBlocking {
        for (scenario in listOf(DemoScenario.INDETERMINATE, DemoScenario.TEMPORARY_FAILURE)) {
            val port = fixture(scenario)
            val result = ReservationEngine(port, Journal()).execute(today, building)
            assertEquals(Status.valueOf(scenario.name), result.status)
            assertEquals(0, port.submissions)
        }
    }

    @Test fun divergentBuildingOrDateStopsBeforeSubmit() = runBlocking {
        for (scenario in listOf(DemoScenario.BUILDING_MISMATCH, DemoScenario.DATE_MISMATCH)) {
            val port = fixture(scenario)
            assertEquals(Status.valueOf(scenario.name), ReservationEngine(port, Journal()).execute(today, building).status)
            assertEquals(0, port.submissions)
        }
    }

    @Test fun savedBuildingAndDateMustBeRevalidated() = runBlocking {
        val underlyingBuilding = fixture()
        val wrongBuilding = object : ReservationPort by underlyingBuilding {
            override suspend fun saveBuilding() = "Torre incorreta"
        }
        assertEquals(Status.BUILDING_MISMATCH, ReservationEngine(wrongBuilding, Journal()).execute(today, building).status)
        assertEquals(0, underlyingBuilding.submissions)
        val underlyingDate = fixture()
        val wrongDate = object : ReservationPort by underlyingDate {
            override suspend fun saveDate() = target.minusDays(1)
        }
        assertEquals(Status.DATE_MISMATCH, ReservationEngine(wrongDate, Journal()).execute(today, building).status)
        assertEquals(0, underlyingDate.submissions)
    }

    @Test fun calendarSelectsOnlyDPlus14AcrossMonthYearAndFebruary() = runBlocking {
        val dates = mapOf("2026-12-02" to "2026-12-16", "2026-11-23" to "2026-12-07",
            "2026-12-22" to "2027-01-05", "2027-02-20" to "2027-03-06",
            "2028-02-15" to "2028-02-29", "2028-02-16" to "2028-03-01")
        for ((start, expected) in dates) {
            val day = LocalDate.parse(start)
            val fake = SimulatedBookker(DemoScenario.CONFIRMED, day, building)
            val datesSelected = mutableListOf<LocalDate>()
            val months = mutableListOf<YearMonth>()
            val port = object : ReservationPort by fake {
                override suspend fun changeMonth(forward: Boolean) = fake.changeMonth(forward).also { months.add(it) }
                override suspend fun selectDate(date: LocalDate): LocalDate? {
                    datesSelected += date
                    return fake.selectDate(date)
                }
            }
            assertEquals(Status.CONFIRMED, ReservationEngine(port, Journal()).execute(day, building).status)
            val exact = LocalDate.parse(expected)
            assertEquals(listOf(exact), datesSelected)
            assertEquals(if (day.month == exact.month) emptyList<YearMonth>() else listOf(YearMonth.from(exact)), months)
        }
    }

    @Test fun calendarUsesSaoPauloDateAcrossUtcMidnight() {
        val clock = Clock.fixed(Instant.parse("2026-12-23T01:30:00Z"), ZoneOffset.UTC)
        val local = reservationNow(clock)
        assertEquals(today, local.toLocalDate())
        assertEquals(target, targetDate(local.toLocalDate()))
    }

    @Test fun invalidCalendarStateStopsWithoutSelectingDate() = runBlocking {
        val fake = fixture()
        val port = object : ReservationPort by fake {
            override suspend fun changeMonth(forward: Boolean) = YearMonth.from(today)
            override suspend fun selectDate(date: LocalDate): LocalDate = error("Calendar failed before selection")
        }
        assertEquals(Status.UNKNOWN_STATE, ReservationEngine(port, Journal()).execute(today, building).status)
        assertEquals(0, fake.submissions)
    }

    @Test fun rejectsUnavailableInputsWithoutSubmit() = runBlocking {
        val scenarios = listOf(DemoScenario.DATE_UNAVAILABLE, DemoScenario.DATE_DISABLED,
            DemoScenario.INVALID_ALLOCATION, DemoScenario.NO_SPOTS, DemoScenario.BUILDING_NOT_FOUND,
            DemoScenario.VEHICLE_UNAVAILABLE, DemoScenario.OFFLINE, DemoScenario.SESSION_EXPIRED,
            DemoScenario.NO_PERMISSION)
        for (scenario in scenarios) {
            val port = fixture(scenario)
            assertEquals(Status.valueOf(scenario.name), ReservationEngine(port, Journal()).execute(today, building).status)
            assertEquals(0, port.submissions)
        }
    }

    @Test fun rejectsOtherVehicleTypeAndChangedVehicleAtReview() = runBlocking {
        val fakeType = fixture()
        val other = object : ReservationPort by fakeType {
            override suspend fun registeredVehicle() = RegisteredVehicle("fixture-bike", VehicleKind.OTHER)
        }
        assertEquals(Status.VEHICLE_UNAVAILABLE, ReservationEngine(other, Journal()).execute(today, building).status)
        val fakeReview = fixture()
        val changed = object : ReservationPort by fakeReview {
            override suspend fun review() = fakeReview.review().copy(vehicle = RegisteredVehicle("other-car", VehicleKind.CAR))
        }
        assertEquals(Status.DATA_MISMATCH, ReservationEngine(changed, Journal()).execute(today, building).status)
        assertEquals(0, fakeType.submissions)
        assertEquals(0, fakeReview.submissions)
    }

    @Test fun successMessageWithoutListingEvidenceRequiresReconciliationOnNextRun() = runBlocking {
        val journal = Journal()
        val fake = fixture(DemoScenario.CONFIRMATION_FAILED)
        val result = ReservationEngine(fake, journal).execute(today, building)
        assertEquals(ReservationResult(Status.CONFIRMATION_FAILED, true), result)
        assertEquals(1, fake.submissions)

        val unavailable = fixture(DemoScenario.INDETERMINATE)
        val stages = mutableListOf<ReservationStage>()
        val blocked = ReservationEngine(unavailable, journal).execute(today, building) { stage, completed ->
            if (!completed) stages.add(stage)
            true
        }
        assertEquals(ReservationResult(Status.INDETERMINATE, true), blocked)
        assertEquals(ReservationStage.RECONCILE, stages.last())
        assertEquals(0, unavailable.submissions)

        val recovered = fixture(DemoScenario.EXISTING)
        assertEquals(ReservationResult(Status.EXISTING, false), ReservationEngine(recovered, journal).execute(today, building))
        assertEquals(0, recovered.submissions)
    }

    @Test fun freshCompleteAbsenceBeforeRetryAllowsExactlyOneNewSubmit() = runBlocking {
        val journal = Journal().apply { mark(target) }
        val port = fixture()
        val stages = mutableListOf<ReservationStage>()
        val result = ReservationEngine(port, journal).execute(today, building) { stage, completed ->
            if (completed) stages.add(stage)
            true
        }
        assertEquals(Status.CONFIRMED, result.status)
        assertTrue(stages.indexOf(ReservationStage.RECONCILE) in 0 until stages.indexOf(ReservationStage.SUBMIT))
        assertEquals(1, port.submissions)
    }

    @Test fun confirmationRejectsRoomWrongBuildingAndIncompleteListing() = runBlocking {
        val finalListings = listOf(
            ReservationListing(true, listOf(ReservationRecord(ResourceKind.ROOM, target, building))),
            ReservationListing(true, listOf(ReservationRecord(ResourceKind.PARKING, target, "Torre incorreta"))),
            ReservationListing(true, listOf(ReservationRecord(ResourceKind.PARKING, target.plusDays(1), building))),
            ReservationListing(false, listOf(ReservationRecord(ResourceKind.PARKING, target, building))),
        )
        for (listing in finalListings) {
            val fixture = fixture()
            val port = object : ReservationPort by fixture {
                override suspend fun listReservations() = if (fixture.submissions == 0) fixture.listReservations() else listing
            }
            assertEquals(ReservationResult(Status.CONFIRMATION_FAILED, true),
                ReservationEngine(port, Journal()).execute(today, building))
        }
    }

    @Test fun cancellationBeforeSubmitAndAfterSubmitKeepsCorrectJournal() = runBlocking {
        val cases = listOf(ReservationStage.CONNECTION, ReservationStage.DATE, ReservationStage.SUBMIT,
            ReservationStage.RETURN_RESERVATIONS)
        for (stopAt in cases) {
            val fake = fixture()
            val journal = Journal()
            val afterSubmit = stopAt == ReservationStage.RETURN_RESERVATIONS
            val result = ReservationEngine(fake, journal).execute(today, building) { stage, completed ->
                stage != stopAt || completed
            }
            assertEquals(ReservationResult(Status.CANCELLED, afterSubmit), result)
            assertEquals(if (afterSubmit) 1 else 0, fake.submissions)
        }
    }

    @Test fun executionPreventsParallelStartsAndRecordsCompletedFixtureOnlyOnce() = runBlocking {
        val execution = Execution()
        val config = Config(building = building)
        val run = checkNotNull(execution.start(config, today.atStartOfDay(), true))
        var entries = 0
        execution.onCompleted = {
            entries++
            assertTrue(it.demo)
            assertEquals(target, it.target)
            assertEquals(Status.CONFIRMED, it.status)
            assertTrue(ReservationStage.VERIFY.label in it.steps)
        }
        val result = execution.simulate(run, fixture(), Journal()) {
            assertNull(execution.start(config, today.atStartOfDay(), true))
            assertNull(execution.simulate(run, fixture(), Journal()))
        }
        assertEquals(Status.CONFIRMED, result?.status)
        assertEquals(1, entries)
        assertNull(execution.simulate(run, fixture(), Journal()))
    }

    @Test fun simulatorCannotReportSuccessAsAnErrorOrSkipVerification() = runBlocking {
        val fake = fixture()
        val badPort = object : ReservationPort by fake {
            override suspend fun open(screen: ReservationScreen) {
                throw ReservationIssue(Status.CONFIRMED)
            }
        }
        assertEquals(Status.UNKNOWN_STATE, ReservationEngine(badPort, Journal()).execute(today, building).status)
        assertEquals(0, fake.submissions)
    }

    @Test fun cancellationAfterSubmitReconcilesAgainstTheSameDataset() = runBlocking {
        val port = fixture()
        val journal = Journal()
        val engine = ReservationEngine(port, journal)
        val result = engine.execute(today, building) { stage, completed ->
            stage != ReservationStage.RETURN_RESERVATIONS || completed
        }
        assertTrue(result.requiresReconciliation)
        assertEquals(Status.CANCELLED, result.status)
        assertEquals(Status.EXISTING, engine.execute(today, building).status)
        assertEquals(1, port.submissions)
        assertFalse(journal.pending(target))
    }

    @Test fun retryDispositionsDoNotRequireAutomaticRetries() {
        assertEquals(RetryDisposition.SUCCESS, ReservationResult(Status.CONFIRMED, false).disposition)
        assertEquals(RetryDisposition.EXISTING, ReservationResult(Status.EXISTING, false).disposition)
        assertEquals(RetryDisposition.TEMPORARY, ReservationResult(Status.OFFLINE, false).disposition)
        assertEquals(RetryDisposition.DATE_NOT_OPEN, ReservationResult(Status.DATE_DISABLED, false).disposition)
        assertEquals(RetryDisposition.DEFINITIVE, ReservationResult(Status.DATE_MISMATCH, false).disposition)
        assertEquals(RetryDisposition.HUMAN_INTERVENTION, ReservationResult(Status.SESSION_EXPIRED, false).disposition)
        assertEquals(RetryDisposition.INDETERMINATE, ReservationResult(Status.CANCELLED, true).disposition)
    }

    @Test fun attemptJournalPersistsAndIsIndependentOfClearingHistory() {
        val values = object : LocalValues {
            val backing = mutableMapOf<String, String>()
            override fun read(key: String) = backing[key]
            override fun write(values: Map<String, String>) { backing.putAll(values) }
        }
        PreferenceAttemptJournal(values).mark(target)
        HistoryStore(values).clear()
        val relaunched = PreferenceAttemptJournal(values)
        assertTrue(relaunched.pending(target))
        relaunched.clear(target)
        assertFalse(PreferenceAttemptJournal(values).pending(target))
    }

    private fun fixture(scenario: DemoScenario = DemoScenario.CONFIRMED) = SimulatedBookker(scenario, today, building)

    private class Journal : AttemptJournal {
        private val dates = mutableSetOf<LocalDate>()
        override fun pending(date: LocalDate) = date in dates
        override fun mark(date: LocalDate) { dates.add(date) }
        override fun clear(date: LocalDate) { dates.remove(date) }
    }
}
