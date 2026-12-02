package br.com.parkingscheduler

import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal enum class Tone { SUCCESS, ATTENTION, ERROR, NEUTRAL }
internal data class ResultMessage(val title: String, val description: String, val tone: Tone, val detail: String? = null)

internal val dateDisplay: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu")
internal val dateTimeDisplay: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu 'às' HH:mm")

internal fun Status.message(building: String = "", date: LocalDate? = null): ResultMessage {
    val result = when (this) {
        Status.EXISTING -> ResultMessage("Reserva já existente",
            "Você já possui estacionamento reservado para esta data. Nenhuma ação adicional foi necessária.", Tone.SUCCESS)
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
        Status.CONFIRMED -> ResultMessage("Reserva confirmada!",
            "Sua reserva de estacionamento foi confirmada para a data selecionada.",
            Tone.SUCCESS,
            date?.let { "Edifício: ${building.ifBlank { "Não configurado" }}. Data: ${it.format(dateDisplay)}." })
        Status.DATE_UNAVAILABLE -> ResultMessage("Data ainda não liberada",
            "A data alvo ainda não está aberta para reservas.", Tone.ATTENTION)
        Status.NO_SPOTS -> ResultMessage("Nenhuma vaga disponível",
            "Nenhuma vaga foi identificada para o edifício e a data consultados.", Tone.ATTENTION)
        Status.CONFIRMATION_FAILED -> ResultMessage(label,
            "A reserva não pôde ser confirmada na listagem. A próxima execução consultará a lista antes de um novo envio.", Tone.ATTENTION)
        Status.DEVICE_LOCKED -> ResultMessage(label, "Desbloqueie o celular para consultar o Bookker.", Tone.ATTENTION)
        Status.BUILDING_NOT_FOUND -> ResultMessage(label, "Confira o nome exato do edifício nas configurações.", Tone.ATTENTION)
        Status.INVALID_ALLOCATION -> ResultMessage(label, "O andar ou turno exibido não está entre as opções do edifício.", Tone.ERROR)
        Status.VEHICLE_UNAVAILABLE -> ResultMessage(label, "A simulação exige um carro já cadastrado.", Tone.ATTENTION)
        Status.TEMPORARY_FAILURE -> ResultMessage(label, "A consulta foi interrompida. Você pode iniciar uma nova execução.", Tone.ATTENTION)
        Status.DATE_MISMATCH -> ResultMessage(label, "A data exibida não corresponde a D+14. Confira o calendário.", Tone.ERROR)
        Status.BUILDING_MISMATCH -> ResultMessage(label, "O edifício exibido não corresponde ao escolhido. Confira a configuração.", Tone.ERROR)
        Status.DATE_DISABLED -> ResultMessage(label, "O calendário desabilitou a data alvo.", Tone.ATTENTION)
        Status.DATA_MISMATCH -> ResultMessage(label, "Os dados revisados divergiram da seleção. Confira o veículo, andar e turno.", Tone.ERROR)
        Status.UNKNOWN_STATE -> ResultMessage(label, "A execução parou porque a tela ou o retorno foi inesperado.", Tone.ATTENTION)
        Status.ERROR -> ResultMessage("Não foi possível concluir", "Confira os detalhes da execução antes de tentar novamente.", Tone.ERROR)
        else -> ResultMessage(label, "", Tone.NEUTRAL)
    }
    return result
}
