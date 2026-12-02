package br.com.parkingscheduler

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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

internal fun bookkerApps(context: Context): List<BookkerApp> {
    val manager = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return manager.queryIntentActivities(launcher, 0).mapNotNull { app ->
        val name = app.loadLabel(manager).toString()
        val pkg = app.activityInfo.packageName
        if (name.contains("bookker", ignoreCase = true) && manager.getLaunchIntentForPackage(pkg) != null) {
            BookkerApp(name, pkg)
        } else null
    }.distinctBy { it.packageName }.sortedBy { it.label }
}

internal fun hasInternet(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
