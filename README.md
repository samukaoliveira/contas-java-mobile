# Contas Mobile

Aplicativo Android para o [Contas Java](https://github.com/samukaoliveira/contas-java). A tela principal usa a interface Angular do [SNFin](https://github.com/samukaoliveira/SNFin-front), empacotada no APK. O aplicativo também mantém a interface Android nativa com acesso por token.

## Recursos

- Visão mensal com saldos, receitas, despesas, lançamentos e faturas.
- Contas, transferências, categorias e subcategorias.
- Lançamentos únicos, recorrentes e parcelados, edição por ocorrência ou série, duplicação e ações em massa.
- Cartões, faturas, pagamentos, estornos e transporte de saldo.
- Comprovantes de até 5 MB, relatórios, saldos por período, limites mensais e histórico.
- Seleção de espaços financeiros autorizados.
- No acesso nativo por token, sessão protegida pelo Android Keystore e instalação de atualizações assinadas disponibilizadas pelo servidor.

## Conectar

1. Inicie o Contas Java conforme o README do servidor.
2. Na primeira abertura, informe a origem HTTPS do servidor, por exemplo `https://contas.exemplo.com`. O endereço deve apontar para o servidor da API e não conter `/api` ou outro caminho.
3. Entre com o usuário e a senha configurados no servidor. Para trocar o endereço, toque em **Servidor**. Para usar o cliente nativo com token, toque em **Acessar com token** na tela de entrada.

O servidor escuta em `127.0.0.1` por padrão. Para acesso remoto, configure um proxy HTTPS com certificado confiável. Emuladores podem usar `http://10.0.2.2:8080` na compilação debug. Para um aparelho via USB, use `adb reverse tcp:8080 tcp:8080` e `http://127.0.0.1:8080` no debug. HTTP transmite dados sem criptografia e é permitido apenas no debug.

A interface empacotada faz chamadas à API do endereço escolhido. As sessões web usam cookies e proteção CSRF. O cliente nativo usa token Bearer. Configure credenciais próprias antes de usar dados reais.

## Compilar

Requisitos

- JDK 17, Android SDK Platform 35 e Build Tools 35.0.0
- Android 8.0 ou superior e Android System WebView atualizado

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assemblePilot
```

O APK debug fica em `app/build/outputs/apk/debug/app-debug.apk`. O piloto fica em `app/build/outputs/apk/pilot/app-pilot.apk`, usa assinatura de teste e identificador `br.com.contas.mobile.teste` para instalação paralela. A versão release de distribuição exige uma chave de assinatura própria. No Windows, use `gradlew.bat`.

O workflow **Android** verifica os arquivos empacotados e disponibiliza os dois APKs nos artefatos da execução.

## Atualizar a interface Angular

Compile o checkout limpo de SNFin-front com `npm ci` e `npm run build`. Em seguida, a partir deste projeto, execute

```bash
python scripts/sync-web.py ../SNFin-front
sha256sum -c web.sha256
```

O manifesto registra o commit de origem e os hashes dos arquivos. Os ajustes específicos do Android ficam em `app/src/main/assets/android.*`.

## Testes de integração

`BackendIntegrationTest` é opcional e cria dados. Use somente um servidor descartável.

```bash
CONTAS_TEST_URL=http://127.0.0.1:8080 CONTAS_TEST_TOKEN=token-de-teste \
  ./gradlew :app:testDebugUnitTest --rerun-tasks
```

Para testar a interface empacotada, compile o piloto e o JAR do Contas Java com JDK 25. Instale Playwright para Python e o Chromium correspondente. O script inicia um servidor local com banco H2 em memória e o encerra ao terminar.

```bash
CONTAS_JAR=/caminho/contas-java/target/contas-java-0.1.0.jar scripts/test-ui.sh
```

Defina `CHROMIUM` para usar um executável Chromium existente e `SNFIN_SCREENSHOTS` para salvar capturas em uma pasta. O teste cobre login, navegação, cadastros, lançamentos, comprovantes, relatórios e histórico em larguras de 320 a 768 pixels. Ele executa a interface do APK no Chromium. A integração com o WebView e o seletor de arquivos nativo ainda requer teste em aparelho ou emulador Android.

## Atualização do cliente nativo

Configure no servidor `CONTAS_APK_PATH`, `CONTAS_VERSION_CODE` e `CONTAS_VERSION_NAME`. Para atualizar uma instalação, o APK deve ter o mesmo identificador e assinatura e um código de versão maior. O piloto tem identificador próprio.
