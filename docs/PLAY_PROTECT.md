# Play Protect e distribuição da Fase 1

## Diagnóstico

A mensagem do Samsung é compatível com a proteção antifraude do Play Protect para apps instalados fora da Play Store que declaram capacidades sensíveis, como acessibilidade. O aviso, sem o diagnóstico interno do Google, não identifica a regra exata aplicada ao APK. Uma assinatura debug válida, a origem no GitHub Actions e o target SDK 35 preservam a identidade da compilação e o comportamento esperado do Android, mas não constituem aprovação de distribuição pela Play Store.

O Cloud recebeu HTTP 403 ao tentar consultar a página oficial indicada. Consulte-a no navegador antes de qualquer submissão. [Orientação do Play Protect para desenvolvedores](https://developers.google.com/android/play-protect/warning-dev-guidance?hl=pt-BR)

## Variantes e permissões

| Variante | ID | Capacidades |
| --- | --- | --- |
| Bookker | `br.com.parkingscheduler` | `ACCESS_NETWORK_STATE` para verificar conexão. A declaração do serviço exige que o chamador tenha `BIND_ACCESSIBILITY_SERVICE`, permissão de sistema para o vínculo. O app não a solicita como `uses-permission`. |
| Demo | `br.com.parkingscheduler.demo` | Configuração e execução simulada em um app separado. O APK não contém o serviço, sua configuração XML, a consulta de aplicativos instalados ou a solicitação de acesso ao estado de rede. |

Ambas usam min SDK 26 e target SDK 35. O manifesto final também contém a permissão de assinatura `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, gerada pelo AndroidX para receptores internos. O receptor de diagnóstico AndroidX exige `DUMP` de quem o chama. O app não solicita `DUMP`. Não solicitam internet, SMS, telefonia, sobreposição, armazenamento, contatos ou visibilidade global de apps. A visibilidade de atividades de launcher fica na variante Bookker para identificar candidatos pelo nome exibido no aparelho. A confirmação do app oficial é responsabilidade do usuário, pois o identificador oficial ainda não foi validado em dispositivo.

O serviço inicia sem inscrição em eventos. Durante uma consulta, registra eventos apenas para o package autorizado e salvo com a consulta real ativada. Confere novamente o package, a autorização, o estado de bloqueio e a janela ativa antes de clicar. Ignora conteúdo de janelas ou nós de outros apps. Ao encerrar, volta a ficar sem eventos. A capacidade Android de recuperar a janela é concedida ao serviço pelo sistema. A limitação ao Bookker é aplicada no código, porque essa capacidade não possui um limite permanente por package no Android.

## Dependências

A GitHub Advisory Database retornou zero alertas para 81 coordenadas Maven verificadas no grafo de execução da variante Bookker e no JUnit. A consulta foi por versão exata e incluiu um controle positivo conhecido. O escopo dessa consulta não inclui as ferramentas de build, o sistema operacional ou falhas ainda não publicadas.

## Distribuição recomendada

- Para validar o front-end, baixe `parking-scheduler-demo-debug` no GitHub Actions. Mantenha o Play Protect ativo. A decisão final de instalar o APK continua com o dispositivo.
- Para testar a integração de forma oficial, obtenha autorização da organização e use a faixa de **teste interno do Google Play Console**. Se a empresa gerencia a distribuição, avalie com o administrador uma distribuição privada via Managed Google Play. A disponibilidade depende da política do dispositivo e das permissões da conta.
- Prepare um AAB release para a variante Bookker com `./gradlew bundleBookkerRelease`, uma chave de upload sob controle do responsável e Play App Signing. Confira os requisitos atuais de target API diretamente no Console antes da submissão. APKs debug do GitHub não são o pacote de distribuição.
- Declare o uso de AccessibilityService no Play Console e forneça a explicação, o consentimento em tela e as evidências solicitadas. O app se declara como um app de automação, sem se apresentar como ferramenta de acessibilidade. A faixa de teste é um canal de distribuição, não uma garantia de aprovação do uso da API pelo Google. [Política de AccessibilityService](https://support.google.com/googleplay/android-developer/answer/10964491) · [Faixas de teste do Google Play](https://support.google.com/googleplay/android-developer/answer/9845334)

Se a instalação autorizada da variante Bookker continuar bloqueada, siga a indicação do Play Protect para o desenvolvedor ou registre o caso com o responsável pela política corporativa. A validação da integração no dispositivo permanece pendente até haver um canal aprovado.
