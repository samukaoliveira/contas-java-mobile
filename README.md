# Contas Mobile

Aplicativo Android nativo em Java para o [Contas Java](https://github.com/samukaoliveira/contas-java). O aplicativo usa a API REST do servidor para consultar e alterar os dados financeiros. As regras de cálculo e a persistência ficam no servidor.

## Recursos

- Resumo mensal com receitas, despesas, saldos e faturas.
- Contas, ajustes de saldo, arquivamento e transferências entre contas.
- Categorias e subcategorias com cores, arquivamento e substituição na exclusão.
- Lançamentos de receita e despesa com conta ou cartão, categoria, observações e comprovantes de até 5 MB.
- Lançamentos únicos, recorrentes e parcelados, com frequências diária, semanal, mensal e anual.
- Edição e exclusão por ocorrência, futuras ou série inteira, duplicação, liquidação e ações em massa.
- Cartões com limite, fechamento, vencimento e conta de pagamento. Consulta de faturas, movimentação de compras, pagamentos parciais, estornos e transporte de saldo com juros.
- Lançamentos externos de cartão com referência e controle de visibilidade.
- Relatórios por período, categoria, conta, cartão e situação, com gráficos e agrupamento diário, semanal, mensal ou anual.
- Limites mensais por categoria, previsão de pendências e cópia entre meses.
- Histórico de alterações e exclusão de movimentações com confirmação.
- Seleção de espaços autorizados e atualização por APK assinado disponibilizado pelo servidor.

O escopo segue as decisões do [backend](https://github.com/samukaoliveira/contas-java/blob/main/docs/decisoes.md). Tags, OFX, Open Finance e integração direta com a API Organizze ficaram fora do escopo dessas decisões.

## Conectar

1. Inicie o servidor seguindo o README do Contas Java e configure um token próprio.
2. Abra o aplicativo e informe a URL base do servidor, sem o sufixo `/api`, e o token autorizado.
3. Se houver mais de um espaço autorizado, use **Opções → Trocar espaço**.

A versão de distribuição exige HTTPS com certificado confiável. A versão debug também aceita HTTP para testes. O token trafega sem criptografia em HTTP, portanto use apenas uma conexão local confiável. O servidor Java escuta em `127.0.0.1` por padrão. Para acesso remoto, configure um proxy HTTPS e a rede do servidor.

Para desenvolvimento com emulador Android, use `http://10.0.2.2:8080`. Para um aparelho conectado por USB, execute `adb reverse tcp:8080 tcp:8080` e use `http://127.0.0.1:8080` no debug.

A opção de lembrar a sessão usa criptografia AES-GCM com chave no Android Keystore. Sair apaga a sessão local. O app precisa de conexão com o servidor para consultar ou gravar dados.

## Compilar

Requisitos

- JDK 17 ou superior compatível com Gradle 8.9
- Android SDK Platform 35 e Build Tools 35.0.0
- Android 8.0 (API 26) ou superior no dispositivo

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug
```

O APK debug fica em `app/build/outputs/apk/debug/app-debug.apk`. No Windows, use `gradlew.bat`. O projeto também pode ser aberto no Android Studio.

Para distribuição, configure uma chave de assinatura no Android Studio e gere o APK release. A compilação `:app:assembleRelease` sem configuração de assinatura produz um APK não assinado. Guarde a chave fora do repositório.

O workflow **Android** executa testes, lint e compilação a cada push ou pull request. O APK debug fica disponível nos artefatos da execução.

## Atualizações

Configure no servidor `CONTAS_APK_PATH`, `CONTAS_VERSION_CODE` e `CONTAS_VERSION_NAME`. O APK precisa ter o mesmo identificador de pacote e a mesma assinatura da instalação existente, além de um código de versão maior. O app verifica esses dados antes de abrir o instalador do Android. O sistema pode solicitar permissão para instalar aplicativos dessa origem.

## Testes de integração

O teste opcional `BackendIntegrationTest` usa a implementação real do cliente HTTP. Ele cria dados financeiros e deve ser executado **somente contra um servidor descartável**.

```bash
CONTAS_TEST_URL=http://127.0.0.1:8080 \
CONTAS_TEST_TOKEN=seu-token-de-teste \
./gradlew :app:testDebugUnitTest --rerun-tasks
```

Sem essas variáveis, o teste de integração é ignorado. Os demais testes verificam valores monetários, endereços, autenticação e tratamento de respostas HTTP.
