package br.com.parkingscheduler

import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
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
    val reservationStage: ReservationStage? = null,
) {
    val target = targetDate(at.toLocalDate())
}

class Execution(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    internal var onCompleted: (Run) -> Unit = {}
    private var sequence = 0L
    private var claimedSimulation = 0L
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

    internal suspend fun simulate(
        request: Run,
        port: ReservationPort,
        journal: AttemptJournal,
        pause: suspend () -> Unit = {},
    ): ReservationResult? {
        if (!claimSimulation(request.id)) return null
        return try {
            val result = ReservationEngine(port, journal).execute(request.at.toLocalDate(), request.config.building) { stage, completed ->
                if (!completed) {
                    if (!updateReservationStage(request.id, stage, false)) return@execute false
                    pause()
                    active(request.id)
                } else {
                    updateReservationStage(request.id, stage, true)
                }
            }
            finishSimulation(request.id, result.status)
            result
        } catch (cancelled: CancellationException) {
            finishSimulation(request.id, Status.CANCELLED)
            throw cancelled
        }
    }

    @Synchronized
    private fun claimSimulation(id: Long): Boolean {
        val current = mutable.value ?: return false
        if (current.id != id || !current.demo || current.status.terminal || claimedSimulation == id) return false
        claimedSimulation = id
        return true
    }

    @Synchronized
    private fun updateReservationStage(id: Long, stage: ReservationStage, completed: Boolean): Boolean {
        val current = mutable.value ?: return false
        if (current.id != id || current.status.terminal || !current.demo) return false
        mutable.value = current.copy(
            status = stage.status,
            reservationStage = stage,
            steps = if (completed) current.steps + stage.label else current.steps,
            stepStatuses = if (completed) current.stepStatuses + stage.status else current.stepStatuses,
        )
        return true
    }

    @Synchronized
    private fun finishSimulation(id: Long, status: Status) {
        val current = mutable.value ?: return
        if (current.id == id && current.demo && !current.status.terminal) {
            check(status.terminal)
            transition(current, status, status.label)
        }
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
