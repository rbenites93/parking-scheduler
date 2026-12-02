package br.com.parkingscheduler

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class DomainTest {
    @Test fun computesDPlus14() {
        assertEquals(LocalDate.parse("2026-12-16"), targetDate(LocalDate.parse("2026-12-02")))
    }

    @Test fun crossesMonth() {
        assertEquals(LocalDate.parse("2026-05-07"), targetDate(LocalDate.parse("2026-04-23")))
    }

    @Test fun crossesYear() {
        assertEquals(LocalDate.parse("2027-01-08"), targetDate(LocalDate.parse("2026-12-25")))
    }

    @Test fun handlesLeapYear() {
        assertEquals(LocalDate.parse("2028-02-29"), targetDate(LocalDate.parse("2028-02-15")))
        assertEquals(LocalDate.parse("2028-03-01"), targetDate(LocalDate.parse("2028-02-16")))
    }

    @Test fun validatesStrictSameDayTimeWindow() {
        assertTrue(validHours("06:30", "07:00"))
        listOf("06:30", "06:29", "24:00", "07:60", "7:00", "").forEach {
            assertFalse(it, validHours("06:30", it))
        }
    }

    @Test fun persistsPreferencesAndEditsBuildingList() {
        val adapter = MemoryValues()
        val store = ConfigStore(adapter)
        assertEquals(Config(), store.load())
        val selected = Config().addBuilding(" Torre A ").addBuilding("Torre B")
        assertEquals(selected, selected.addBuilding("torre a"))
        assertEquals(selected, selected.addBuilding(" "))
        val config = selected.removeBuilding("Torre B")
            .copy(start = "08:00", end = "09:00", enabled = true, bookker = "test.fixture")
        store.save(config)
        assertEquals(listOf("Torre A"), config.buildings)
        assertEquals("Torre A", config.building)
        assertEquals(config, ConfigStore(adapter).load())
    }

    @Test fun validatesConnectivityAndPermissionBeforeLaunch() {
        assertEquals(Status.OFFLINE, prerequisiteFailure(false, true))
        assertEquals(Status.NO_PERMISSION, prerequisiteFailure(true, false))
        assertNull(prerequisiteFailure(true, true))
    }

    @Test fun transitionsCancelAndRejectParallelOrStaleRuns() {
        val engine = Execution()
        val now = LocalDateTime.parse("2026-12-02T06:30")
        val first = checkNotNull(engine.start(Config(), now, false))
        assertNull(engine.start(Config(), now, true))
        assertFalse(engine.update(first.id, Status.EXISTING))
        assertTrue(engine.update(first.id, Status.CHECKING_INTERNET))
        assertTrue(engine.update(first.id, Status.OPENING))
        assertTrue(engine.update(first.id, Status.QUERYING))
        engine.cancel()
        assertEquals(Status.CANCELLED, engine.state.value?.status)
        assertFalse(engine.update(first.id, Status.EXISTING))
        val next = checkNotNull(engine.start(Config(), now, true))
        assertFalse(engine.update(first.id, Status.ERROR))
        assertEquals(next, engine.state.value)
    }

    private class MemoryValues : LocalValues {
        private val values = mutableMapOf<String, String>()
        override fun read(key: String): String? = values[key]
        override fun write(values: Map<String, String>) { this.values.putAll(values) }
    }
}
