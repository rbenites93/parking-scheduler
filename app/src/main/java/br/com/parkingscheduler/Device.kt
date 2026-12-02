package br.com.parkingscheduler

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

internal class Preferences(context: Context) : LocalValues {
    private val prefs: SharedPreferences = context.getSharedPreferences("parking", Context.MODE_PRIVATE)
    override fun read(key: String): String? = prefs.getString(key, null)
    override fun write(values: Map<String, String>) {
        prefs.edit {
            values.forEach { (key, value) -> putString(key, value) }
        }
    }
}

internal data class BookkerApp(val label: String, val packageName: String)
