package br.com.parkingscheduler

import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class UiUxDomainTest {
    private val at = LocalDateTime.of(2026, 12, 2, 6, 30)

    @Test fun historyPersistsBothModesWithSummaryAndDuration() {
        val values = MemoryValues()
        val store = HistoryStore(values)
        store.record(entry(1, false))
        val demo = entry(2, true).copy(building = "Área, A | B", steps = listOf("Ação 1", "Ação | 2"))
        store.record(demo)
        val loaded = HistoryStore(values).load()
        assertEquals(listOf(demo, entry(1, false)), loaded)
        assertTrue(loaded[0].summary().contains("Simulação Demo"))
        assertTrue(loaded[1].summary().contains("Consulta Bookker"))
        assertEquals(2_500L, loaded.first().durationMillis)
    }

    @Test fun historyOrdersByExecutionTimeAndKeepsNewestThirty() {
        val store = HistoryStore(MemoryValues())
        (34 downTo 0).forEach { store.record(entry(it, it % 2 == 0)) }
        val all = store.load()
        assertEquals(30, all.size)
        assertEquals((34 downTo 5).map { at.plusMinutes(it.toLong()) }, all.map { it.at })
    }

    @Test fun clearingHistoryPreservesOldConfiguration() {
        val values = MemoryValues()
        values.write(mapOf("buildings" to "Torre A\nTorre B", "building" to "Torre B",
            "start" to "06:00", "end" to "07:15", "last" to "Última versão"))
        val store = HistoryStore(values)
        store.record(entry(1, true))
        store.clear()
        assertTrue(store.load().isEmpty())
        assertEquals("", values.read("last"))
        assertEquals(Config(listOf("Torre A", "Torre B"), "Torre B", "06:00", "07:15"), ConfigStore(values).load())
    }

    @Test fun historyIgnoresMalformedRows() {
        val values = MemoryValues()
        val store = HistoryStore(values)
        store.record(entry(1, true))
        values.write(mapOf("history_v1" to "invalid\n${values.read("history_v1")}"))
        assertEquals(listOf(entry(1, true)), store.load())
    }

    @Test fun eachSimulationTerminatesAndRecordsItsExpectedResult() = runBlocking {
        var clock = 10L
        val engine = Execution { clock }
        val values = MemoryValues()
        val history = HistoryStore(values)
        engine.onCompleted = { history.record(HistoryEntry.from(it)) }
        val journal = PreferenceAttemptJournal(values)
        DemoScenario.entries.forEachIndexed { index, scenario ->
            val start = at.plusSeconds(index.toLong())
            val config = Config(building = "Torre A")
            val run = checkNotNull(engine.start(config, start, true))
            val port = SimulatedBookker(scenario, start.toLocalDate(), config.building)
            val result = engine.simulate(run, port, journal) { clock += 400L }
            val stored = history.load().first()
            assertEquals(Status.valueOf(scenario.name), result?.status)
            assertEquals(result?.status, stored.status)
            assertEquals(run.target, stored.target)
            assertEquals(config.building, stored.building)
            assertTrue(stored.demo)
            assertTrue(checkNotNull(stored.durationMillis) >= 400L)
            assertEquals(Status.WAITING.label, stored.steps.first())
        }
        assertEquals(DemoScenario.entries.size, history.load().size)
    }

    @Test fun cancellationStopsSimulationAndRealRunsRejectSimulationSteps() = runBlocking {
        val engine = Execution()
        val demo = checkNotNull(engine.start(Config(), at, true))
        val port = SimulatedBookker(DemoScenario.CONFIRMED, at.toLocalDate(), "")
        val journal = PreferenceAttemptJournal(MemoryValues())
        assertEquals(Status.CANCELLED, engine.simulate(demo, port, journal) { engine.cancel() }?.status)
        assertNull(engine.simulate(demo, port, journal))
        assertEquals(listOf(Status.WAITING, Status.CANCELLED), engine.state.value?.stepStatuses)
        val real = checkNotNull(engine.start(Config(), at, false))
        assertNull(engine.simulate(real, port, journal))
        assertFalse(engine.update(real.id, Status.CONFIRMED))
        assertEquals(Status.WAITING, engine.state.value?.status)
    }

    @Test fun messagesIdentifyStatusesAndConfirmationDetails() {
        val titles = mapOf(
            Status.EXISTING to "Reserva já existente",
            Status.NOT_FOUND to "Nenhuma reserva encontrada",
            Status.INDETERMINATE to "Não foi possível confirmar a reserva",
            Status.OFFLINE to "Sem conexão",
            Status.SESSION_EXPIRED to "Autenticação necessária",
            Status.NO_PERMISSION to "Permissão necessária",
            Status.CANCELLED to "Execução cancelada",
            Status.CONFIRMED to "Reserva confirmada!",
            Status.DATE_UNAVAILABLE to "Data ainda não liberada",
            Status.NO_SPOTS to "Nenhuma vaga disponível",
            Status.CONFIRMATION_FAILED to "Falha na confirmação",
            Status.DEVICE_LOCKED to "Dispositivo bloqueado",
        )
        titles.forEach { (status, expected) ->
            assertEquals(expected, status.message().title)
            assertTrue(status.message().description.isNotBlank())
        }
        assertTrue(Status.CONFIRMED.message("Torre A", LocalDate.of(2026, 12, 16))
            .detail == "Edifício: Torre A. Data: 16/12/2026.")
    }

    private fun entry(minute: Int, demo: Boolean) = HistoryEntry(at.plusMinutes(minute.toLong()),
        LocalDate.of(2026, 12, 16), "Torre A", demo, Status.EXISTING, 2_500L, listOf("Consulta concluída"))

    private class MemoryValues : LocalValues {
        private val state = mutableMapOf<String, String>()
        override fun read(key: String) = state[key]
        override fun write(values: Map<String, String>) { state.putAll(values) }
    }
}
