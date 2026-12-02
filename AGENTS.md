# Parking Scheduler

Use o checkout existente em `/workspace/parking-scheduler` nas tarefas Cloud. Leia `docs/REQUIREMENTS.md` e `docs/PROGRESS.md` antes de alterar a automação.

- Execute `./gradlew testBookkerDebugUnitTest testDemoDebugUnitTest assembleDemoRelease compileBookkerDebugKotlin lintBookkerDebug lintDemoDebug` com JDK 17 ou 21 e SDK 35.
- Mantenha a configuração e o diagnóstico no aparelho. Use dados fictícios nos testes e na documentação.
- Restrinja ações de acessibilidade ao package confirmado e a telas identificadas. Qualquer tela desconhecida ou consulta inconclusiva deve falhar de forma conservadora.
- Preserve a consulta da Fase 1. A criação de reservas e o agendamento exigem solicitação explícita.
- Atualize `docs/PROGRESS.md` com evidências de build, testes e validação física. Identifique cenários simulados.

- Distribua apenas a Demo via workflow manual de `main` com o ambiente `demo-signing`. Preserve as tags de distribuição, o certificado da Demo, as chaves de preferências, os IDs Android e o APK Bookker em revisão.
- A cada versão distribuída, incremente o código em `distribution/demo.properties` e siga `docs/DISTRIBUTION.md`. Execute também `python3 -B -m unittest discover -s scripts -p 'test_*.py'`.
- Na Fase 2A, conecte o motor de reserva somente a fixtures Demo. Preserve as proteções e a consulta real existente. Uma evolução autorizada deve implementar o contrato `ReservationPort` e reaproveitar as verificações do motor.
- O APK Dev só serve para validação simulada no PR. Gere-o com `assembleDemoDev` e verifique o ID `br.com.parkingscheduler.demo.dev`. A publicação permanente continua no workflow protegido.
