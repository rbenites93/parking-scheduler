package br.com.parkingscheduler

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings

internal object BookkerIntegration {
    const val available = true
    fun connected() = BookkerService.connected != null
    fun settings(context: Context) = context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun start(context: Context, run: Run) {
        val service = BookkerService.connected
        val failure = prerequisiteFailure(hasInternet(context), service != null)
        if (failure != null) {
            execution.update(run.id, failure)
            return
        }
        val launch = bookkerApps(context).firstOrNull { it.packageName == run.config.bookker }
            ?.let { context.packageManager.getLaunchIntentForPackage(it.packageName) }
        if (launch == null) {
            execution.update(run.id, Status.ERROR, "Confirme o Bookker instalado em Configuração")
            return
        }
        if (isLocked(context)) {
            execution.update(run.id, Status.ERROR, "Desbloqueie a tela antes de executar")
            return
        }
        execution.update(run.id, Status.OPENING)
        runCatching {
            val activeService = checkNotNull(service)
            check(activeService.begin(run))
            context.startActivity(launch)
            execution.update(run.id, Status.QUERYING)
        }.onFailure {
            execution.update(run.id, Status.ERROR, "Não foi possível iniciar a consulta ao Bookker")
        }
    }
}

internal fun isLocked(context: Context) =
    context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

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
