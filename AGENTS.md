# Parking Scheduler

Use o checkout existente em `/workspace/parking-scheduler` nas tarefas Cloud. Leia `docs/REQUIREMENTS.md` e `docs/PROGRESS.md` antes de alterar a automação.

- Execute `./gradlew testBookkerDebugUnitTest testDemoDebugUnitTest assembleDemoDebug compileBookkerDebugKotlin lintBookkerDebug lintDemoDebug` com JDK 17 ou 21 e SDK 35.
- Mantenha a configuração e o diagnóstico no aparelho. Use dados fictícios nos testes e na documentação.
- Restrinja ações de acessibilidade ao package confirmado e a telas identificadas. Qualquer tela desconhecida ou consulta inconclusiva deve falhar de forma conservadora.
- Preserve a consulta da Fase 1. A criação de reservas e o agendamento exigem solicitação explícita.
- Atualize `docs/PROGRESS.md` com evidências de build, testes e validação física. Identifique cenários simulados.

- Na Fase 1.5, publique apenas o artefato `parking-scheduler-demo-ui-ux-debug`. Preserve o ID Demo, as chaves de preferências e o APK Bookker submetido ao Google.
