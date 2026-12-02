# Parking Scheduler

Aplicativo Android em português brasileiro para consultar reservas de estacionamento no Bookker com a sessão já aberta. A Fase 1 faz consultas manuais e calcula a data alvo com 14 dias corridos de antecedência. A criação de reservas e o agendamento fazem parte de fases futuras.

## Instalação pelo celular

1. Abra [GitHub Actions](https://github.com/rbenites93/parking-scheduler/actions/workflows/android.yml) e escolha uma execução manual aprovada que exiba o artifact `parking-scheduler-demo-v<versão>-<execução>`.
2. Extraia `parking-scheduler-demo-v<versão>.apk` e consulte `build-info.json` para validar a revisão, o certificado e o SHA-256 do APK. Mantenha o Play Protect ativo.
3. Abra **Ajuda → Sobre o aplicativo** e confira a versão, variante e build.

A Demo 0.1.6 usa uma chave permanente após o provisionamento descrito no [guia de distribuição](docs/DISTRIBUTION.md). A 0.1.5 do GitHub Actions usa um certificado debug anterior. A troca de chave exige uma reinstalação, que apaga os dados locais. Se quiser preservar esses dados, mantenha a 0.1.5 instalada até decidir pela migração.

Com a variante **Bookker** instalada por um canal aprovado, siga os passos abaixo para validar a integração.

4. Para a consulta real, confirme seu app Bookker no seletor **Aplicativo Bookker**. O diagnóstico mostra o identificador do app instalado. Encontre o app no mesmo perfil Android e confirme que a opção corresponde à cópia oficial já autenticada.
5. Toque em **Configurar acessibilidade**, selecione **Parking Scheduler** nos serviços instalados e confirme o acesso se autorizado pela sua organização. Se a política do dispositivo ou perfil bloquear o serviço, pare e registre a restrição.
6. Adicione seu edifício se desejar, ative a consulta real e toque em **Salvar configuração**. A preferência de edifício fica no aparelho. A consulta verifica as reservas de estacionamento em qualquer edifício.
7. Com o celular desbloqueado e online, toque em **Executar agora**. Observe o Bookker e volte ao Parking Scheduler para ler o resultado. Ao sair do Bookker durante a consulta, as ações param. Volte diretamente ao acompanhamento e use **Cancelar execução** enquanto a execução estiver ativa.

O modo real consulta exclusivamente **Reservas → Minhas reservas → Próximos 30 dias**. Para detectar uma reserva, o serviço precisa identificar estacionamento e uma data inequívoca no mesmo item acessível. Uma lista vazia precisa apresentar a mensagem conhecida no contexto confirmado. Listas parciais, carregando ou com estrutura desconhecida podem resultar em **Consulta indeterminada**. Compare o resultado com a listagem manual quando isso acontecer.

## Desenvolvimento

Requisitos do build: JDK 17 ou 21, Android SDK Platform 35 e Build Tools 35.0.0. Android 8.0 (API 26) é a versão mínima do app.

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.0"
./gradlew testBookkerDebugUnitTest testDemoDebugUnitTest assembleDemoRelease compileBookkerDebugKotlin lintBookkerDebug lintDemoDebug
```

O APK Demo sem assinatura fica em `app/build/outputs/apk/demo/release/app-demo-release-unsigned.apk`. A distribuição usa exclusivamente o workflow manual com assinatura. A pipeline também pode ser executada manualmente na aba Actions quando o workflow estiver disponível na branch padrão.

- [Requisitos e limites](docs/REQUIREMENTS.md)
- [Progresso e roteiro de validação](docs/PROGRESS.md)

- [Análise do Play Protect e distribuição](docs/PLAY_PROTECT.md)

## Fase 2A · motor de reserva simulado

A Demo calcula D+14 no horário de São Paulo. Cadastre um edifício fictício e selecione um cenário no Início. A execução percorre a consulta inicial, o formulário, o calendário e a consulta final. Uma mensagem de sucesso só vira confirmação quando a listagem completa contém estacionamento para a data e o edifício esperados.

A CI do PR pode publicar `parking-scheduler-demo-phase-2a-development`. Extraia `app-demo-dev.apk` e abra **Parking Scheduler Demo Dev** com o Play Protect ativo. O ID `br.com.parkingscheduler.demo.dev` permite instalar ao lado da Demo anterior. Os dados da Dev são separados e sua assinatura debug pode variar entre execuções da CI. O canal permanente continua separado.

Veja o [modelo do motor e os cenários](docs/REQUIREMENTS.md#fase-2a) e o [roteiro de validação](docs/PROGRESS.md#fase-2a).
