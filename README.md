# Parking Scheduler

Aplicativo Android em português brasileiro para consultar reservas de estacionamento no Bookker com a sessão já aberta. A Fase 1 faz consultas manuais e calcula a data alvo com 14 dias corridos de antecedência. A criação de reservas e o agendamento fazem parte de fases futuras.

## Instalação pelo celular

1. Abra [GitHub Actions](https://github.com/rbenites93/parking-scheduler/actions/workflows/android.yml), selecione uma execução verde e baixe **parking-scheduler-demo-ui-ux-debug** em **Artifacts**.
2. Extraia o ZIP e abra `app-demo-debug.apk`. Mantenha o Play Protect ativo. Caso o dispositivo bloqueie a instalação, use um canal aprovado conforme a [orientação de distribuição](docs/PLAY_PROTECT.md).
3. Abra **Parking Scheduler Demo**. Em **Configuração**, salve o edifício e os horários. Na página **Início**, escolha um cenário e toque em **Executar agora**. O **Histórico** mostra os detalhes e permite copiar o resumo.

A Demo 0.1.5 mantém o ID `br.com.parkingscheduler.demo` e as preferências da edição anterior se o Android aceitar a atualização. Consulte o resultado **Demo update signature** no resumo do GitHub Actions. Com certificados diferentes, a atualização por cima não é possível. Mantenha sua versão instalada se quiser preservar as preferências. Desinstalar apaga os dados locais, inclusive o histórico.

A Fase 1.5 publica apenas o APK Demo. O aplicativo mostra a próxima data alvo calculada e informa que o agendamento automático ainda está indisponível.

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
./gradlew testBookkerDebugUnitTest testDemoDebugUnitTest assembleDemoDebug compileBookkerDebugKotlin lintBookkerDebug lintDemoDebug
```

O APK Demo fica em `app/build/outputs/apk/demo/debug/app-demo-debug.apk`. A pipeline também pode ser executada manualmente na aba Actions quando o workflow estiver disponível na branch padrão.

- [Requisitos e limites](docs/REQUIREMENTS.md)
- [Progresso e roteiro de validação](docs/PROGRESS.md)

- [Análise do Play Protect e distribuição](docs/PLAY_PROTECT.md)
