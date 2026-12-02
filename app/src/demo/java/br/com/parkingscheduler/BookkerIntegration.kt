package br.com.parkingscheduler

import android.content.Context

@Suppress("UNUSED_PARAMETER")
internal object BookkerIntegration {
    const val available = false
    fun connected() = false
    fun settings(context: Context) = Unit
    fun start(context: Context, run: Run) {
        error("A demonstração não abre o Bookker")
    }
}

@Suppress("UNUSED_PARAMETER")
internal fun bookkerApps(context: Context): List<BookkerApp> = emptyList()

@Suppress("UNUSED_PARAMETER")
internal fun hasInternet(context: Context) = false
