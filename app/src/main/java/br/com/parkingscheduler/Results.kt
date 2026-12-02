package br.com.parkingscheduler

import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal enum class Tone { SUCCESS, ATTENTION, ERROR, NEUTRAL }
internal data class ResultMessage(val title: String, val description: String, val tone: Tone)

internal val dateDisplay: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu")
internal val dateTimeDisplay: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu 'às' HH:mm")

internal fun Status.message(building: String = "", date: LocalDate? = null): ResultMessage {
    val result = when (this) {
        Status.EXISTING -> ResultMessage("Reserva já existente",
            "Você já possui uma reserva de estacionamento para esta data. Nenhuma ação adicional é necessária.", Tone.SUCCESS)
        Status.NOT_FOUND -> ResultMessage("Nenhuma reserva encontrada",
            "Não foi identificada uma reserva de estacionamento para a data consultada.", Tone.NEUTRAL)
        Status.INDETERMINATE -> ResultMessage("Não foi possível confirmar a reserva",
            "As informações disponíveis não foram suficientes para concluir a consulta com segurança.", Tone.ATTENTION)
        Status.OFFLINE -> ResultMessage("Sem conexão",
            "Verifique sua conexão com a internet e tente novamente.", Tone.ERROR)
        Status.SESSION_EXPIRED -> ResultMessage("Autenticação necessária",
            "Abra o Bookker e realize a autenticação antes de tentar novamente.", Tone.ATTENTION)
        Status.NO_PERMISSION -> ResultMessage("Permissão necessária",
            "A integração com o Bookker depende das permissões autorizadas no dispositivo.", Tone.ATTENTION)
        Status.CANCELLED -> ResultMessage(label, "A execução foi interrompida pelo usuário.", Tone.NEUTRAL)
        Status.CONFIRMED -> ResultMessage("Reserva confirmada com sucesso",
            "Edifício: ${building.ifBlank { "Não configurado" }}. Data: ${date?.format(dateDisplay) ?: "Não informada"}.", Tone.SUCCESS)
        Status.DATE_UNAVAILABLE -> ResultMessage("Data ainda não liberada",
            "A data alvo ainda não está aberta para reservas.", Tone.ATTENTION)
        Status.NO_SPOTS -> ResultMessage("Nenhuma vaga disponível",
            "Nenhuma vaga foi identificada para o edifício e a data consultados.", Tone.ATTENTION)
        Status.CONFIRMATION_FAILED -> ResultMessage(label,
            "A reserva não pôde ser confirmada na listagem. Confira a data antes de tentar novamente.", Tone.ATTENTION)
        Status.DEVICE_LOCKED -> ResultMessage(label, "Desbloqueie o celular para consultar o Bookker.", Tone.ATTENTION)
        Status.ERROR -> ResultMessage("Não foi possível concluir", "Confira os detalhes da execução antes de tentar novamente.", Tone.ERROR)
        else -> ResultMessage(label, "", Tone.NEUTRAL)
    }
    return result
}

private val query = listOf(Status.CHECKING_INTERNET, Status.OPENING, Status.QUERYING)
private val booking = query + listOf(Status.SELECTING_BUILDING, Status.SELECTING_DATE, Status.BOOKING, Status.VERIFYING)

internal enum class DemoScenario(val result: Status, val states: List<Status>, val future: Boolean = false) {
    EXISTING(Status.EXISTING, query + Status.EXISTING),
    NOT_FOUND(Status.NOT_FOUND, query + Status.NOT_FOUND),
    INDETERMINATE(Status.INDETERMINATE, query + Status.INDETERMINATE),
    OFFLINE(Status.OFFLINE, listOf(Status.CHECKING_INTERNET, Status.OFFLINE)),
    CANCELLED(Status.CANCELLED, query + Status.CANCELLED),
    CONFIRMED(Status.CONFIRMED, booking + Status.CONFIRMED, true),
    DATE_UNAVAILABLE(Status.DATE_UNAVAILABLE, booking.take(5) + Status.DATE_UNAVAILABLE, true),
    NO_SPOTS(Status.NO_SPOTS, booking.take(4) + Status.NO_SPOTS, true),
    CONFIRMATION_FAILED(Status.CONFIRMATION_FAILED, booking + Status.CONFIRMATION_FAILED, true),
    DEVICE_LOCKED(Status.DEVICE_LOCKED, listOf(Status.CHECKING_INTERNET, Status.DEVICE_LOCKED));
}
