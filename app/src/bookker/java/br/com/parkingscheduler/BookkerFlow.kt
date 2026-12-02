package br.com.parkingscheduler

internal const val RESERVATIONS = "Reservas"
internal const val MINE = "Minhas reservas"
internal const val PERIOD = "Próximos 30 dias"
internal val otherPeriods = listOf("Esta semana", "Este mês", "Este ano", "Próximo ano")

internal enum class LookupStep { OPEN_RESERVATIONS, SELECT_MINE, OPEN_PERIOD, SELECT_PERIOD, READ }

internal sealed interface LookupAction {
    data object Wait : LookupAction
    data object Read : LookupAction
    data class Click(val label: String, val next: LookupStep) : LookupAction
    data class Advance(val next: LookupStep) : LookupAction
}

internal fun lookupAction(step: LookupStep, labels: Set<String>): LookupAction {
    fun has(label: String) = normalized(label) in labels
    val optionsOpen = has(PERIOD) && otherPeriods.count(::has) >= 2
    return when (step) {
        LookupStep.OPEN_RESERVATIONS -> when {
            has(MINE) && has("Para outros") -> LookupAction.Advance(LookupStep.SELECT_MINE)
            has("Início") && has(RESERVATIONS) -> LookupAction.Click(RESERVATIONS, LookupStep.SELECT_MINE)
            else -> LookupAction.Wait
        }
        LookupStep.SELECT_MINE -> if (has(MINE) && has("Para outros") && !optionsOpen) {
            LookupAction.Click(MINE, LookupStep.OPEN_PERIOD)
        } else LookupAction.Wait
        LookupStep.OPEN_PERIOD -> when {
            optionsOpen -> LookupAction.Advance(LookupStep.SELECT_PERIOD)
            has(MINE) && has("Para outros") ->
                (listOf(PERIOD) + otherPeriods).filter(::has).singleOrNull()?.let {
                    LookupAction.Click(it, LookupStep.SELECT_PERIOD)
                } ?: LookupAction.Wait
            else -> LookupAction.Wait
        }
        LookupStep.SELECT_PERIOD -> if (optionsOpen) LookupAction.Click(PERIOD, LookupStep.READ) else LookupAction.Wait
        LookupStep.READ -> if (has(MINE) && has("Para outros") && has(PERIOD) && !optionsOpen &&
            otherPeriods.none(::has)
        ) LookupAction.Read else LookupAction.Wait
    }
}

internal fun isAuthorizedPackage(requested: String, saved: String?, enabled: Boolean, own: String): Boolean =
    enabled && requested.isNotBlank() && requested != own && requested == saved
