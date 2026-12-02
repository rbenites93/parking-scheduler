package br.com.parkingscheduler

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class BookkerService : AccessibilityService() {
    companion object {
        internal var connected: BookkerService? = null
            private set
    }

    private val preferences by lazy { Preferences(this) }
    private val handler = Handler(Looper.getMainLooper())
    private var run: Run? = null
    private var step = LookupStep.OPEN_RESERVATIONS
    private var deadline = 0L
    private var settleUntil = 0L
    private var observedBookker = false
    private var foreignSince: Long? = null
    private var previousPeriodWasEmpty = false
    private var candidate: Status? = null
    private var candidateSince = 0L
    private val tick = Runnable { inspect() }

    override fun onServiceConnected() {
        configureEvents()
        connected = this
    }

    private fun configureEvents(pkg: String = packageName, enabled: Boolean = false) {
        serviceInfo = serviceInfo.apply {
            packageNames = arrayOf(pkg)
            eventTypes = if (enabled) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_VIEW_SELECTED
            } else 0
        }
    }

    private fun authorized(request: Run): Boolean =
        isAuthorizedPackage(request.config.bookker, preferences.read("bookker"),
            preferences.read("enabled") == "true", packageName) && execution.active(request.id)

    internal fun begin(request: Run): Boolean {
        if (!authorized(request) || isLocked(this)) return false
        handler.removeCallbacks(tick)
        configureEvents(request.config.bookker, enabled = true)
        run = request
        step = LookupStep.OPEN_RESERVATIONS
        observedBookker = false
        foreignSince = null
        previousPeriodWasEmpty = false
        candidate = null
        deadline = SystemClock.uptimeMillis() + 30_000
        settleUntil = 0
        handler.post(tick)
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val request = run ?: return
        if (event?.packageName?.toString() == request.config.bookker && execution.active(request.id)) {
            // Require a fresh, stable listing after window changes or loading updates.
            candidate = null
        }
    }

    override fun onInterrupt() = stop(Status.NO_PERMISSION)

    override fun onDestroy() {
        if (connected === this) connected = null
        run?.let { execution.update(it.id, Status.NO_PERMISSION) }
        run = null
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun stop(status: Status, detail: String = status.label) {
        run?.let { execution.update(it.id, status, detail) }
        clearRun()
    }

    private fun clearRun() {
        run = null
        handler.removeCallbacks(tick)
        configureEvents()
    }

    private fun inspect() {
        val request = run ?: return
        if (!execution.active(request.id)) {
            clearRun()
            return
        }
        if (!authorized(request) || isLocked(this)) {
            stop(Status.CANCELLED, "Consulta interrompida · autorização revogada ou tela bloqueada")
            return
        }
        if (!hasInternet(this)) {
            stop(Status.OFFLINE)
            return
        }
        val now = SystemClock.uptimeMillis()
        if (now >= deadline) {
            stop(Status.INDETERMINATE, "Consulta indeterminada · etapa sem confirmação: " + step.description())
            return
        }
        val root = rootInActiveWindow
        if (root?.packageName?.toString() != request.config.bookker) {
            candidate = null
            if (root != null && observedBookker && foreignSince == null) foreignSince = now
        } else if (foreignSince == null && now >= settleUntil) {
            observedBookker = true
            inspectWindow(root, request, now)
        }
        if (run != null && foreignSince?.let { now - it >= 4_000 } == true) {
            stop(Status.INDETERMINATE, "Consulta indeterminada · Bookker saiu do primeiro plano")
        }
        if (run != null) handler.postDelayed(tick, 300)
    }

    private fun inspectWindow(root: AccessibilityNodeInfo, request: Run, now: Long) {
        val nodes = visibleTree(root)
        if (nodes.isEmpty()) return
        val labels = nodes.flatMap { it.info.labels() }
        val keys = labels.map(::normalized).toSet()
        if (keys.any { it == "sessao expirada" || it == "sua sessao expirou" }) {
            stop(Status.SESSION_EXPIRED)
            return
        }
        val mineSelected = nodes.indices.any { index ->
            nodes[index].info.labels().any { normalized(it) == normalized(MINE) } &&
                generateSequence(index) { nodes[it].parent.takeIf { parent -> parent >= 0 } }
                    .take(3).takeWhile { it != 0 }.any {
                        val info = nodes[it].info
                        info.isSelected || (info.isCheckable && info.isChecked)
                    }
        }
        val explicitlyEmpty = normalized(EMPTY_MESSAGE) in keys
        val busy = nodes.any { it.info.className?.toString()?.endsWith("ProgressBar") == true } ||
            keys.any { it in setOf("carregando", "carregando...", "carregando…") }
        if (step == LookupStep.OPEN_PERIOD && mineSelected && normalized(PERIOD) !in keys) {
            previousPeriodWasEmpty = explicitlyEmpty
        }
        if (step in setOf(LookupStep.OPEN_PERIOD, LookupStep.READ) && !mineSelected) {
            candidate = null
            return
        }
        if (busy) {
            candidate = null
            return
        }
        when (val action = lookupAction(step, keys)) {
            LookupAction.Wait -> candidate = null
            is LookupAction.Advance -> advance(request, action.next, now)
            is LookupAction.Click -> if (click(nodes, action.label, request, root.windowId)) {
                advance(request, action.next, now)
            }
            LookupAction.Read -> {
                val rows = rows(nodes)
                val result = classify(ReservationsScreen(true, true, false, labels, rows), request.target)
                if (result == Status.INDETERMINATE || (result == Status.NOT_FOUND && previousPeriodWasEmpty)) {
                    candidate = null
                    return
                }
                if (candidate != result) {
                    candidate = result
                    candidateSince = now
                } else if (now - candidateSince >= 1_500) stop(result)
            }
        }
    }

    private fun advance(request: Run, next: LookupStep, now: Long) {
        execution.update(request.id, Status.QUERYING, step.description())
        step = next
        settleUntil = now + 900
    }

    private data class Node(val info: AccessibilityNodeInfo, val parent: Int)

    private fun click(nodes: List<Node>, label: String, request: Run, windowId: Int): Boolean {
        val pkg = request.config.bookker
        if (!authorized(request) || isLocked(this)) return false
        val active = rootInActiveWindow ?: return false
        if (active.packageName?.toString() != pkg || active.windowId != windowId) return false
        val key = normalized(label)
        val targets = nodes.indices.filter { index -> nodes[index].info.labels().any { normalized(it) == key } }
            .mapNotNull { index ->
                generateSequence(index) { nodes[it].parent.takeIf { parent -> parent >= 0 } }
                    .take(4).map { nodes[it].info }
                    .firstOrNull { it.isEnabled && it.isClickable && it.packageName?.toString() == pkg }
            }.distinct()
        return targets.singleOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun rows(nodes: List<Node>): List<ReservationRow> = nodes.indices.mapNotNull { parking ->
        if (nodes[parking].info.labels().none { normalized(it) == "estacionamento" }) return@mapNotNull null
        // Use the nearest Android collection item explicitly reporting one row.
        // A date elsewhere in the same window cannot prove that a parking row matches.
        val row = generateSequence(parking) { nodes[it].parent.takeIf { parent -> parent >= 0 } }
            .firstOrNull { nodes[it].info.collectionItemInfo?.rowSpan == 1 } ?: return@mapNotNull null
        val labels = nodes.indices.filter { index ->
            generateSequence(index) { nodes[it].parent.takeIf { parent -> parent >= 0 } }.any { it == row }
        }.flatMap { nodes[it].info.labels() }
        ReservationRow(labels)
    }.distinct()

    private fun visibleTree(root: AccessibilityNodeInfo): List<Node> {
        val nodes = mutableListOf<Node>()
        var incomplete = false
        fun visit(node: AccessibilityNodeInfo, parent: Int, depth: Int) {
            if (node.packageName != root.packageName || !node.isVisibleToUser) return
            if (depth > 40 || nodes.size >= 1200) {
                incomplete = true
                return
            }
            val index = nodes.size
            nodes += Node(node, parent)
            for (child in 0 until node.childCount) {
                if (incomplete) break
                node.getChild(child)?.let { visit(it, index, depth + 1) }
            }
        }
        visit(root, -1, 0)
        return if (incomplete) emptyList() else nodes
    }

    private fun AccessibilityNodeInfo.labels() = listOfNotNull(text?.toString(), contentDescription?.toString()).distinct()

    private fun LookupStep.description() = when (this) {
        LookupStep.OPEN_RESERVATIONS -> "Menu Reservas"
        LookupStep.SELECT_MINE -> "Minhas reservas"
        LookupStep.OPEN_PERIOD -> "Seletor de período"
        LookupStep.SELECT_PERIOD -> "Próximos 30 dias"
        LookupStep.READ -> "Leitura da lista de reservas"
    }
}
