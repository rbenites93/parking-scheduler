package br.com.parkingscheduler

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class ParkingApplication : Application() {
    private lateinit var store: HistoryStore
    private val entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    internal val history = entries.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        store = HistoryStore(Preferences(this))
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
