package br.com.parkingscheduler

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookkerSimulationTest {
    private val target = LocalDate.parse("2026-12-16")
    private val emptyScreen = ReservationsScreen(true, true, false, listOf(EMPTY_MESSAGE), emptyList())
    private val parking = ReservationRow(listOf("Estacionamento", "16/12/2026"))

    @Test fun limitsConsultationToCurrentSavedAuthorization() {
        val own = "test.scheduler"
        assertTrue(isAuthorizedPackage("test.bookker", "test.bookker", true, own))
        assertFalse(isAuthorizedPackage("test.bookker", "test.other", true, own))
        assertFalse(isAuthorizedPackage("test.bookker", "test.bookker", false, own))
        assertFalse(isAuthorizedPackage("test.bookker", null, true, own))
        assertFalse(isAuthorizedPackage("", "", true, own))
        assertFalse(isAuthorizedPackage(own, own, true, own))
    }

    @Test fun followsOnlyKnownReservationNavigation() {
        fun labels(vararg values: String) = values.map(::normalized).toSet()
        assertEquals(LookupAction.Wait, lookupAction(LookupStep.OPEN_RESERVATIONS, labels("Reservas")))
        assertEquals(LookupAction.Click(RESERVATIONS, LookupStep.SELECT_MINE),
            lookupAction(LookupStep.OPEN_RESERVATIONS, labels("Início", "Reservas")))
        assertEquals(LookupAction.Click(MINE, LookupStep.OPEN_PERIOD),
            lookupAction(LookupStep.SELECT_MINE, labels(MINE, "Para outros")))
        assertEquals(LookupAction.Click("Esta semana", LookupStep.SELECT_PERIOD),
            lookupAction(LookupStep.OPEN_PERIOD, labels(MINE, "Para outros", "Esta semana")))
        val menu = labels(PERIOD, "Esta semana", "Este mês")
        assertEquals(LookupAction.Click(PERIOD, LookupStep.READ), lookupAction(LookupStep.SELECT_PERIOD, menu))
        assertEquals(LookupAction.Wait, lookupAction(LookupStep.READ, menu))
        assertEquals(LookupAction.Read, lookupAction(LookupStep.READ, labels(MINE, "Para outros", PERIOD)))
    }

    @Test fun recognizesOnlyParkingAndTargetInSameRow() {
        assertEquals(Status.EXISTING, classify(emptyScreen.copy(labels = emptyList(), rows = listOf(parking)), target))
        val split = listOf(ReservationRow(listOf("Estacionamento", "17/12/2026")),
            ReservationRow(listOf("Sala", "16/12/2026")))
        assertEquals(Status.INDETERMINATE, classify(emptyScreen.copy(labels = emptyList(), rows = split), target))
        val ambiguous = parking.copy(labels = parking.labels + "18/12/2026")
        assertEquals(Status.INDETERMINATE,
            classify(emptyScreen.copy(labels = emptyList(), rows = listOf(ambiguous)), target))
    }

    @Test fun recognizesExplicitEmptyStateOnlyInConfirmedIdleListing() {
        assertEquals(Status.NOT_FOUND, classify(emptyScreen, target))
        listOf(
            emptyScreen.copy(busy = true),
            emptyScreen.copy(myReservationsConfirmed = false),
            emptyScreen.copy(next30DaysConfirmed = false),
            emptyScreen.copy(labels = emptyList()),
            emptyScreen.copy(labels = listOf("Erro de conexão")),
            emptyScreen.copy(labels = listOf(EMPTY_MESSAGE, "Estacionamento")),
            emptyScreen.copy(rows = listOf(parking)),
        ).forEach { assertEquals(Status.INDETERMINATE, classify(it, target)) }
    }
}
