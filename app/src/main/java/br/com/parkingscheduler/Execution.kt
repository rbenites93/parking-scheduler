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
) {
    val target = targetDate(at.toLocalDate())
}

class Execution {
    private var sequence = 0L
    private val mutable = MutableStateFlow<Run?>(null)
    val state = mutable.asStateFlow()

    @Synchronized
    fun start(config: Config, at: LocalDateTime, demo: Boolean): Run? {
        if (mutable.value?.status?.terminal == false) return null
        return Run(++sequence, config, at, demo).also { mutable.value = it }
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
        mutable.value = current.copy(status = next, steps = current.steps + detail)
        return true
    }

    @Synchronized
    fun cancel() {
        mutable.value?.let { update(it.id, Status.CANCELLED) }
    }

    fun active(id: Long): Boolean = state.value?.let { it.id == id && !it.status.terminal } == true
}

internal val execution = Execution()
