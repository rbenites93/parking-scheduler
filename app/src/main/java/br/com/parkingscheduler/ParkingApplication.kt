package br.com.parkingscheduler

import android.app.Application
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class ParkingApplication : Application() {
    private lateinit var store: HistoryStore
    internal lateinit var demoJournal: AttemptJournal
        private set
    private val entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    internal val history = entries.asStateFlow()

    private var fixtureKey: Triple<DemoScenario, LocalDate, String>? = null
    private var fixture: SimulatedBookker? = null

    internal fun simulator(scenario: DemoScenario, today: LocalDate, building: String): SimulatedBookker {
        val key = Triple(scenario, today, building)
        val previous = fixture
        if (fixtureKey == key && previous != null) return previous
        return SimulatedBookker(scenario, today, building).also {
            fixtureKey = key
            fixture = it
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = HistoryStore(Preferences(this))
        demoJournal = PreferenceAttemptJournal(Preferences(this, durable = true))
        entries.value = store.load()
        execution.onCompleted = {
            store.record(HistoryEntry.from(it))
            entries.value = store.load()
        }
    }

    internal fun clearHistory() {
        store.clear()
        entries.value = emptyList()
    }
}
