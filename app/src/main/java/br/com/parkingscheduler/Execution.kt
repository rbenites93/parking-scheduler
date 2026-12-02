package br.com.parkingscheduler

import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Run(
    val id: Long,
    val config: Config,
    val at: LocalDateTime,
    val demo: Boolean,
    val status: Status = Status.WAITING,
    val steps: List<String> = listOf(Status.WAITING.label),
    val stepStatuses: List<Status> = listOf(Status.WAITING),
    val startedAtMillis: Long = 0,
    val durationMillis: Long? = null,
) {
    val target = targetDate(at.toLocalDate())
}

class Execution(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    internal var onCompleted: (Run) -> Unit = {}
    private var sequence = 0L
    private val mutable = MutableStateFlow<Run?>(null)
    val state = mutable.asStateFlow()

    @Synchronized
    fun start(config: Config, at: LocalDateTime, demo: Boolean): Run? {
        if (mutable.value?.status?.terminal == false) return null
        return Run(++sequence, config, at, demo, startedAtMillis = clock()).also { mutable.value = it }
    }

    @Synchronized
    fun update(id: Long, next: Status, detail: String = next.label): Boolean {
        val current = mutable.value ?: return false
        if (current.id != id || current.status.terminal) return false
        val allowed = when (current.status) {
            Status.WAITING -> next == Status.CHECKING_INTERNET
            Status.CHECKING_INTERNET -> next in setOf(Status.OPENING, Status.OFFLINE, Status.NO_PERMISSION)
            Status.OPENING -> next in setOf(Status.QUERYING, Status.NO_PERMISSION)
            Status.QUERYING -> next in setOf(Status.QUERYING, Status.EXISTING, Status.NOT_FOUND, Status.INDETERMINATE,
                Status.SESSION_EXPIRED, Status.NO_PERMISSION, Status.OFFLINE)
            else -> false
        }
        if (!allowed && next !in setOf(Status.CANCELLED, Status.ERROR)) return false
        transition(current, next, detail)
        return true
    }

    @Synchronized
    internal fun advanceSimulation(id: Long, scenario: DemoScenario): Boolean {
        val current = mutable.value ?: return false
        if (current.id != id || !current.demo || current.status.terminal) return false
        val completed = current.stepStatuses.drop(1)
        if (scenario.states.take(completed.size) != completed) return false
        val next = scenario.states.getOrNull(completed.size) ?: return false
        transition(current, next, if (next == Status.OPENING) "Abertura simulada do Bookker" else next.label)
        return true
    }

    private fun transition(current: Run, next: Status, detail: String) {
        val changed = current.copy(
            status = next,
            steps = current.steps + detail,
            stepStatuses = current.stepStatuses + next,
            durationMillis = if (next.terminal) (clock() - current.startedAtMillis).coerceAtLeast(0) else null,
        )
        if (next.terminal) onCompleted(changed)
        mutable.value = changed
    }

    @Synchronized
    fun cancel() {
        mutable.value?.let { update(it.id, Status.CANCELLED) }
    }

    fun active(id: Long): Boolean = state.value?.let { it.id == id && !it.status.terminal } == true
}

internal val execution = Execution()
