# Requisitos

## Fase 1

O app salva uma lista editável de edifícios, o edifício selecionado, o horário inicial (06h30), o limite (07h00), a ativação inicialmente desligada e o package confirmado. O horário limite deve ser posterior ao inicial no mesmo dia. Os horários e os dias úteis são parâmetros para o agendamento futuro. A consulta manual pode ser iniciada a qualquer hora.

A consulta exige internet validada pelo Android, serviço de acessibilidade conectado e Bookker confirmado no perfil corrente. Usa o calendário local do aparelho e soma 14 dias corridos, inclusive na virada do ano. O Bookker usa a sessão existente. A automação consulta apenas as próprias reservas no filtro de 30 dias.

- **Reserva existente** exige uma data completa reconhecida no mesmo item acessível do tipo Estacionamento.
- **Reserva não encontrada** exige a mensagem explícita de período vazio, sem informação conflitante, na tela e no período confirmados.
- **Consulta indeterminada** cobre evidência insuficiente, tela inesperada, ausência de confirmação, lista parcial e timeout.
- A perda de conectividade, permissão indisponível, cancelamento e sessão explicitamente expirada têm resultados próprios.

Edifícios e horários ficam em SharedPreferences com backup desabilitado e exclusão explícita da transferência do Android 12 ou superior. A aplicação não solicita acesso à internet, credenciais ou permissão para descobrir todos os apps. O seletor usa a visibilidade limitada a apps que oferecem atividade de lançamento e exibe candidatos com nome Bookker. Somente o identificador explicitamente confirmado e ainda instalado pode receber ações. O log armazena mensagens fixas e o último resultado real, sem copiar conteúdo do Bookker.

## Fase 1.5

A navegação inferior oferece Início, Histórico, Configuração e Ajuda. O painel exibe D+14, preferências salvas, modo atual e última execução. O acompanhamento mostra apenas as etapas alcançadas como concluídas, permite cancelamento e oferece cópia local do resumo. O agendamento continua indisponível.

O histórico compartilha a infraestrutura de SharedPreferences. Registra apenas execuções finalizadas, com até 30 entradas por instalação, ordenadas por horário de início. O tipo Demo ou real identifica cada registro. A duração usa relógio monotônico e a limpeza exige confirmação. A atualização com assinatura compatível mantém os valores de configuração da Demo anterior.

Os cenários Demo funcionam sem interagir com Bookker. A confirmação, a indisponibilidade de data ou vagas e a falha na confirmação são identificadas como simulações de fases futuras. A variante Bookker mantém a consulta da Fase 1 e suas permissões e controles de segurança.

## Fase 1.6

A Demo 0.1.6 conserva ID, preferências e histórico. A Ajuda exibe versão, variante, commit e data UTC. A distribuição requer o workflow manual em `main` após aprovação dos testes e lint, uma chave Demo estável separada da integração Bookker e um certificado previamente fixado. O catálogo de tags bloqueia regressão de código. O artifact contém o APK e um relatório de SHA-256 e procedência. Releases públicas precisam de autorização própria.

## Fases futuras

A Fase 2 poderá reutilizar a data alvo, as preferências, a máquina de estados e a consulta para evitar duplicidades. O fluxo deverá selecionar carro, edifício exato e data D+14, manter o veículo cadastrado e validar andar e turno antes de reservar. Após o sucesso, deverá confirmar a reserva em Minhas reservas no período de 30 dias.

A Fase 3 incluirá agendamento em dias úteis, retentativas dentro da janela, notificações, reinicialização, política de bateria e validação de execução em segundo plano.
