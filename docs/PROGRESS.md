# Progresso

## Fase 1

- Aplicativo Kotlin e Compose Material 3. `MainActivity` apresenta a configuração e o acompanhamento. `Device` adapta SharedPreferences, conectividade e descoberta do Bookker.
- `Execution` controla o ciclo de vida de uma consulta e descarta atualizações de execuções canceladas ou anteriores. `BookkerFlow` define as ações de navegação conhecidas e `BookkerService` as aplica exclusivamente à janela do package autorizado.
- O modo demonstração permite simular reserva encontrada, período vazio ou consulta indeterminada. O resultado simulado não substitui o histórico real.
- Testes JVM de domínio e persistência via adaptador em memória em `DomainTest`. Telas fictícias em `BookkerSimulationTest`. A integração com SharedPreferences e as árvores reais de acessibilidade fazem parte do roteiro no dispositivo.

## Verificação no Cloud

- `./gradlew --no-daemon testDebugUnitTest assembleDebug` concluído com JDK 17, SDK 35 e Gradle 8.11.1.
- 11 testes passaram: 8 de domínio e 3 de simulação. A assinatura do APK debug foi verificada com `apksigner`.

## Validação no celular

1. Instale o APK da revisão e confira que a consulta real começa desativada. Simule as três respostas e cancele uma execução enquanto a barra de progresso está visível.
2. Adicione dois edifícios fictícios, salve e reabra o aplicativo. Confira horários, seleção e lista. Tente salvar com limite igual ou anterior ao horário inicial.
3. Se autorizado, confirme o nome e o package do Bookker oficial no seletor. Execute com acessibilidade desligada e, em outro teste, sem conectividade. Confira os estados correspondentes sem abertura do Bookker.
4. Com internet, sessão aberta e acessibilidade concedida, execute a consulta com o celular desbloqueado. Observe se navega por **Reservas → Minhas reservas → Próximos 30 dias**. O seletor pode permanecer indeterminado se o Bookker não fornecer o estado selecionado à acessibilidade.
5. Confira a data D+14 e compare o resultado com a lista real. Teste, quando os dados existentes permitirem, período vazio, estacionamento na data alvo e outros recursos. Não crie uma reserva apenas para testar a Fase 1.
6. Se houver falha, registre apenas a etapa exibida, o resultado esperado e se o perfil corporativo permite o serviço. Preserve nomes de edifícios, placas, datas de reservas reais, imagens internas e credenciais.

O acesso ao Bookker real e a compatibilidade com perfis corporativos aguardam teste físico. Nenhuma validação em tela bloqueada foi feita.

## Validação do bloqueio no Samsung

O APK debug da Fase 1 foi baixado pelo usuário e bloqueado durante a instalação. A variante Demo separa a validação da interface da validação real do Bookker. Consulte a [análise de permissões, assinatura e distribuição](PLAY_PROTECT.md).

- Build Cloud das duas variantes concluído, com lint e 20 testes aprovados (12 na Bookker e 8 na Demo).
- A assinatura debug v2 e o target SDK 35 foram conferidos nos APKs locais. O manifesto e o DEX da Demo foram verificados sem o serviço. O primeiro [build de CI com as duas variantes](https://github.com/rbenites93/parking-scheduler/actions/runs/46882561760) publicou os artefatos.
- `bundleBookkerRelease` gerou um AAB sem assinatura. A submissão ao Play Console e a instalação da Demo no Samsung ainda não foram realizadas.

## Fase 1.5

A validação anterior informada pelo usuário confirmou instalação e abertura da Demo no Samsung, configuração e persistência do edifício, D+14, execução simulada e resultado de reserva existente. A versão 0.1.5 ainda precisa de validação no dispositivo.

O usuário relata que o Bookker foi bloqueado pelo Play Protect, que o VirusTotal não retornou detecções em 02/12/2026 e que o APK foi submetido à revisão oficial. O SHA-256 informado é `457cf4284a3fe6d2097c378755360c58deb439c5b65710e40702c190fe19cdd4`. O artefato submetido fica preservado. A CI da Fase 1.5 gera apenas o APK Demo e compila o código da variante Bookker para verificação de compatibilidade.

### Roteiro da Demo 0.1.5

1. Confira a assinatura no resumo do Actions antes de atualizar. Se incompatível, preserve a versão instalada e teste em outro dispositivo disponível.
2. Passe ou pule a introdução e reabra o aplicativo para verificar que ela aparece uma só vez.
3. Confira edifício e horários existentes após uma atualização aceita. Adicione dois edifícios fictícios, confira a confirmação da remoção e teste um horário limite inválido.
4. Execute os cenários Demo, incluindo confirmação futura, sem conexão simulada e cancelamento manual. Confira o D+14, as etapas realizadas, o resultado e a cópia do resumo.
5. Reabra o app, confira a ordem e os detalhes do histórico, teste o diálogo de limpeza e confira a interface com fonte ampliada.

### Verificação no Cloud

- 34 execuções de testes JVM passaram, 19 em Bookker e 15 em Demo, incluindo os 20 testes anteriores e sete casos novos executados nas duas variantes.
- A compilação Bookker e a geração do APK Demo funcionaram. O lint das duas variantes concluiu sem erros.
- O APK Demo preserva `br.com.parkingscheduler.demo`, com versão 0.1.5 (código 3) e assinatura debug v2 válida. A compatibilidade de atualização depende do certificado do APK anterior.

## Fase 1.6

O usuário confirmou a instalação física da Demo 0.1.5 no Samsung. Esta fase acrescenta versão e procedência na Ajuda, assinatura release exclusiva da Demo e distribuição manual protegida. O APK Bookker original em revisão continua referenciado pelo SHA-256 registrado na Fase 1.5.

O artifact da Demo 0.1.5 contém apenas o APK. A chave debug do runner não ficou disponível para migração. A integração GitHub respondeu HTTP 403 à consulta da chave pública para Actions Secrets e à criação do ambiente de assinatura. O provisionamento depende de um administrador com acesso a [Settings → Environments](https://github.com/rbenites93/parking-scheduler/settings/environments).

- A verificação Cloud aprovou 38 testes JVM (21 Bookker e 17 Demo) e 3 testes Python, compilou Bookker e Demo release e concluiu lint sem erros.
- Dois APKs locais com códigos 4 e 5 foram assinados com uma chave descartável. As verificações confirmaram o mesmo applicationId e certificado, hashes diferentes e rejeição de uma impressão digital incorreta. Esses APKs e a chave descartável não foram distribuídos.
- O [GitHub Actions do PR](https://github.com/rbenites93/parking-scheduler/actions/runs/46895450365) aprovou a verificação de pacote e build usando checkout, setup-java e setup-gradle v5. O job de distribuição depende de provisionamento e acionamento em main. A atualização física permanece pendente.

## Fase 2A

Baseada na revisão final do PR #4. O motor de reserva utiliza o contrato `ReservationPort` com o simulador fictício. A consulta real, o AccessibilityService, a assinatura permanente e a referência do APK Bookker submetido ao Google foram preservados. O APK Dev usa outro ID e pode coexistir com a Demo instalada.

### Roteiro de validação no Samsung

1. Baixe o artifact `parking-scheduler-demo-phase-2a-development` do Actions do PR. Extraia o APK e instale **Parking Scheduler Demo Dev** com o Play Protect ativo.
2. Na Dev, salve um edifício fictício. Execute **Reserva criada e validada** e acompanhe a consulta final. Repita o cenário na mesma sessão e confira que a reserva existente encerra a nova execução.
3. Execute **Mensagem de sucesso sem reserva na lista**. Confira que não há confirmação. Em nova execução, verifique a etapa de reconciliação anterior a qualquer novo envio.
4. Teste a divergência de data ou edifício e cancele uma execução antes do envio. Confirme as etapas não concluídas e o resultado no histórico. A validação física desta fase está pendente.

### Verificação no Cloud

A compilação da Demo release e Dev e do código Bookker foi concluída. Os 76 testes JVM das duas variantes principais passaram (40 Bookker e 36 Demo), assim como os 3 testes Python. O lint das duas variantes principais passou sem erros. O APK Dev compilado foi verificado com a assinatura debug e com o ID isolado. A inspeção do manifesto e do DEX confirmou a ausência do AccessibilityService e das permissões de rede e visibilidade de apps usadas pela integração real.
