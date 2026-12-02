# Assinatura e distribuição da Demo

A Demo usa o ID `br.com.parkingscheduler.demo`. A partir da 0.1.6, a distribuição é manual e usa um APK release assinado por uma chave dedicada à Demo. A variante Bookker é compilada para verificação de compatibilidade. Sua assinatura, suas permissões e o APK submetido ao Google ficam preservados. Nenhuma chave Bookker deve ser reutilizada na Demo.

## Provisionamento inicial

A chave debug da Demo 0.1.5 foi criada no runner e o artifact guardou apenas o APK. O certificado público embutido no APK não permite recuperar a chave privada. Uma chave permanente nova exige uma última reinstalação para quem já tem a edição debug. A desinstalação apaga os dados locais. Mantenha a edição instalada caso queira preservar esses dados.

Um responsável com acesso de administração e um cofre privado deve gerar um PKCS12 dedicado, com alias `parking-demo`, chave RSA de pelo menos 3072 bits e senha forte única para o arquivo e a entrada. Um exemplo de geração interativa, em um terminal confiável, é:

```sh
umask 077
keytool -genkeypair -storetype PKCS12 -keystore demo.p12 -alias parking-demo \
  -keyalg RSA -keysize 3072 -validity 15000 -dname 'CN=Parking Scheduler Demo'
keytool -list -v -storetype PKCS12 -keystore demo.p12 -alias parking-demo
```

Guarde o arquivo cifrado e a senha em armazenamento privado com controle de acesso. Mantenha duas cópias protegidas do PKCS12, separadas da senha. Teste periodicamente uma restauração em ambiente privado, comparando a impressão digital do certificado. Se a senha ou o arquivo forem perdidos sem backup, a mesma identidade de atualização não poderá ser restaurada. Em caso de suspeita de comprometimento, suspenda distribuições e defina uma migração controlada. A chave do Bookker e o caso do Play Protect são independentes.

No navegador do celular, entre no GitHub com a conta administradora e abra [Settings → Environments](https://github.com/rbenites93/parking-scheduler/settings/environments). Se necessário, habilite a versão para computador no navegador.

1. Crie o ambiente `demo-signing`. Em **Deployment branches and tags**, permita somente a branch `main`. Use revisores de ambiente quando a opção estiver disponível.
2. Em **Environment secrets**, adicione `DEMO_KEYSTORE_BASE64` com o conteúdo Base64 em uma linha do arquivo PKCS12 e `DEMO_KEYSTORE_PASSWORD` com a senha do arquivo e da entrada. O Base64 é material privado. Prepare-o e transfira-o pelo cofre ou pela sessão confiável do responsável.
3. Em **Environment variables**, adicione `DEMO_SIGNING_CERT_SHA256` com os 64 dígitos hexadecimais da impressão digital SHA-256 do certificado, sem separadores. Esse valor é público.

Os valores privados devem ser inseridos diretamente no ambiente do GitHub ou gravados por um administrador autorizado. Evite chat, campos de issue, commits, saída de terminal e repositórios de backup. A CI entrega os segredos somente à etapa de assinatura, usa um diretório temporário privado e remove o material ao terminar.

## Publicar uma nova versão de teste

1. Atualize `distribution/demo.properties` no PR. Incremente `versionName` e `versionCode`. O primeiro código permanente é 4.
2. Após revisão e merge autorizado em `main`, abra **Actions → Android → Run workflow**, selecione `main` e execute. O job de distribuição depende da aprovação de testes, lint e compilação da mesma revisão.
3. A CI verifica a assinatura e o pacote. As tags anotadas `demo-distribution/<versionCode>` registram o último código e a impressão digital pública. Preserve essas tags. A CI recusa códigos menores, reutilização de código para outro commit e troca da identidade de assinatura. A reexecução com o mesmo commit e código é permitida.
4. Em **Artifacts**, baixe a Demo da execução e extraia `parking-scheduler-demo-v0.1.6.apk` e `build-info.json`. O arquivo de informações registra a revisão, a data UTC, o SHA-256 do APK individual, o certificado e os resultados.

O GitHub Actions entrega artifacts como ZIP. Um APK em GitHub Releases do repositório público seria distribuição pública. A publicação por releases exige autorização própria. Os artifacts exigem uma sessão GitHub e podem ser acessados por pessoas com leitura do repositório público. O acionamento manual controla a publicação, sem oferecer sigilo de binário.

Em **Ajuda → Sobre o aplicativo**, confira a versão, a variante e o identificador do build. Depois da primeira instalação com a chave permanente, abra o APK sucessor por cima com o Play Protect ativo. Para validar no Samsung, cadastre um edifício fictício, execute uma consulta Demo, atualize para um código maior e confira a configuração e a entrada no histórico. A assinatura estável não garante aprovação pelo Play Protect.
