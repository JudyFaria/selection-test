# Prompts usados com a IA

Como pedido no convite do teste, aqui estão os prompts que usei. A ferramenta foi o **Claude Code** (Anthropic), no terminal do Codespace.

Os prompts estão como os digitei (com os erros de digitação), em ordem cronológica e agrupados por sessão. Abaixo de cada um há um resumo da resposta da IA, para mostrar como a conversa foi conduzida. Os resumos foram escritos pela própria IA a partir do histórico das sessões. As respostas completas são longas e ficaram fora daqui. Saídas de terminal que colei ficam recolhidas, e notificações automáticas da ferramenta foram omitidas.

**Como usei a IA:** primeiro pedi um plano em etapas (entender os conceitos → rodar o projeto como veio → implementar e testar). Em cada etapa pedi que a explicação fosse registrada em `docs/estudo/`, para eu poder consultar depois, e rodei os comandos no meu terminal para conferir.

## Sessão 1 — 03/12

**1.** (21:20 UTC)

> claude, este é um teste de seleção para uma vaga de estágio, eu não as tecnoogias e nem sei como fazê-lo. Usarei o pouco conhecimento de IA que tenho para tentar fazer. Minha idéia é a seguinte: verificarei quais tecnologias/stacks o teste precisa, daí adicionarei as skills referentes e talvez criar agentes para me ajudar nisso também. Depois executar/implementar. O que acha disso?

**Resposta (resumo):** A IA leu o enunciado e explicou o que o teste pede. Achou que skills e agentes seriam exagero para um projeto tão pequeno, e disse que o maior risco era a entrevista: eu precisaria entender o código. Propôs um plano em 4 passos: (1) entender os conceitos, (2) rodar o projeto como veio, (3) implementar em etapas (schema → resolver → paginação → erros → testes), (4) escrever o README.

## Sessão 2 — 03/12

**2.** (21:38 UTC)

> me retorne o plano que ficou na sessão anterior

**Resposta (resumo):** Recuperou o plano da sessão anterior a partir do histórico e repetiu os 4 passos.

**3.** (21:38 UTC)

> ok, vamos para o 1

**Resposta (resumo):** Explicou o passo 1: o que é GraphQL (schema e resolver), o que é o DGS e o cálculo da paginação (`offset / 2000` dá o módulo e `offset % 2000` dá a posição dentro dele), com os 4 casos do enunciado. Terminou com um exercício para eu testar se tinha entendido (offset 3995, limite 10).

**4.** (21:42 UTC)

> coloque essa explicação num arquivo md para eu conseguuir ter uma melhor visualização e conseguir resgatar depois para eventuais duvidas

**Resposta (resumo):** Salvou a explicação em `estudo/01-conceitos.md`, com a resposta do exercício escondida e a lista dos próximos passos.

## Sessão 3 — 05/12

**5.** (15:59 UTC)

> seguindo o plano, que está presente tbm no arquio de estudo, vamos para o passo 2

**Resposta (resumo):** Subiu a API REST e o backend Kotlin e testou os endpoints. Descobriu que o Gradle do projeto não roda com o Java 25 (o erro só mostra `25.0.5.0.2`) e resolveu usando o JDK 21. Registrou tudo em `estudo/02-rodando-o-projeto.md`.

**6.** (16:10 UTC)

> o problema agora é que vc rodou, eu nem sei o que foi feito direito, mesmo com o arquivo criado. rodei no meu terminal e não rodou:

<details><summary>saída do terminal que colei</summary>

```text
@JudyFaria ➜ /workspaces/selection-test (master) $ python rest-api/server.py
Traceback (most recent call last):
  File "/workspaces/selection-test/rest-api/server.py", line 76, in <module>
    server = ThreadingHTTPServer(("0.0.0.0", port), Handler)
  File "/usr/local/python/3.14.2/lib/python3.14/socketserver.py", line 457, in __init__
    self.server_bind()
    ~~~~~~~~~~~~~~~~^^
  File "/usr/local/python/3.14.2/lib/python3.14/http/server.py", line 148, in server_bind
    socketserver.TCPServer.server_bind(self)
    ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~^^^^^^
  File "/usr/local/python/3.14.2/lib/python3.14/socketserver.py", line 478, in server_bind
    self.socket.bind(self.server_address)
    ~~~~~~~~~~~~~~~~^^^^^^^^^^^^^^^^^^^^^
OSError: [Errno 98] Address already in use
@JudyFaria ➜ /workspaces/selection-test (master) $
```

</details>



**Resposta (resumo):** Reconheceu o erro: tinha deixado os servidores rodando em segundo plano, por isso a porta 8000 estava ocupada. Desligou os servidores e explicou o erro `Address already in use`. Passou os comandos para eu rodar sozinha em 3 terminais e se comprometeu a não rodar mais nada no meu lugar sem avisar.

**7.** (16:19 UTC)

<details><summary>saída do terminal que colei</summary>

```text
@JudyFaria ➜ /workspaces/selection-test (master) $ python rest-api/server.py
REST API disponível em http://localhost:8000
127.0.0.1 - - [05/Dec/2026 16:12:35] "GET / HTTP/1.1" 404 -
127.0.0.1 - - [05/Dec/2026 16:17:14] "GET /platform HTTP/1.1" 404 -
127.0.0.1 - - [05/Dec/2026 16:17:30] "GET / HTTP/1.1" 404 -
```

</details>

**Resposta (resumo):** Explicou que os `404` do log não eram erro do servidor: eu tinha acessado `/` e `/platform` (sem o "s"). Listou os 3 endereços que existem para eu testar.

**8.** (16:26 UTC)

> não entendi o item 4, onde vejo essa resposta do kotlin?

**Resposta (resumo):** Explicou que a resposta do GraphQL aparece no terminal onde roda o `curl`, que o navegador não serve porque o GraphQL usa POST, o que faz cada parte do comando `curl` e o que significa a query `__typename`.

**9.** (16:35 UTC)

> ok adicione o /gradlew bootRun no arquivo de estudo e uma explicação melhor sobre essa parte que tive duvida

**Resposta (resumo):** Atualizou `02-rodando-o-projeto.md` com o `./gradlew bootRun` e com a explicação dos dois terminais, do POST e do `curl`.

## Sessão 4 — 05/12

**10.** (16:38 UTC)

> ook, vamos para o passo 3 do plano

**Resposta (resumo):** Começou o passo 3 criando o schema GraphQL: a query `platformPhotos` e os tipos `PhotoPage` e `Photo`. Explicou as escolhas de nome (`hasNextPage` em vez do `hasMore` da REST) e o uso de `ID!`, e disse que a faixa de `limit` não cabe no schema e seria validada no resolver.

**11.** (16:51 UTC)

> eu entendi pela explicação do conceito 1, então segue

**Resposta (resumo):** Escreveu uma primeira versão do resolver (`@DgsQuery`), que só lia um módulo. Corrigiu um erro seu da etapa anterior (o DGS não estava encontrando o schema) e testou a query no servidor real.

**12.** (16:59 UTC)

> antes, comece o arquivo do passo 3, e me mostre como testar com esse kotlin atual

**Resposta (resumo):** Criou `estudo/03-implementando.md` e me mostrou como testar a versão atual, incluindo um teste que falha de propósito (offset 1990, limite 30) para mostrar o que faltava fazer.

**13.** (17:01 UTC)

> sobre o schemas, eu não poderia apenas alterar o nome da pasta para schemas ao inves de continuar com graphql? uma vez que a pasta pai já se chama graphql?

**Resposta (resumo):** Concordou com a minha ideia de renomear a pasta, com um ajuste: o DGS procura `schema` (no singular), não `schemas`. Moveu o arquivo para `schema/` e tirou a configuração extra que tinha criado.

**14.** (17:09 UTC)

> continua

**Resposta (resumo):** Implementou a paginação que atravessa módulos: um laço que completa a página com o módulo seguinte. Testou os casos do enunciado e confirmou no log da REST que são no máximo 3 chamadas (1 de módulos e 2 de fotos).

**15.** (17:12 UTC)

> siga

**Resposta (resumo):** Implementou o tratamento de erros: `BAD_REQUEST` para parâmetros inválidos, `NOT_FOUND` para plataforma inexistente e `UNAVAILABLE` para falha da REST. Nos testes descobriu que `platformId` como `Long` gerava um erro interno confuso, e passou a recebê-lo como texto e validar no código.

**16.** (17:17 UTC)

> ok, crie os testes

**Resposta (resumo):** Criou os testes, com um servidor REST falso que conta as chamadas: 41 testes passando. Para conferir se os testes pegavam erros, quebrou o código de propósito. Na terceira tentativa um teste travou, e o código principal ficou com o defeito aplicado. A IA parou e explicou o que estava pendente.

**17.** (17:29 UTC)

> arrume tudo, de forma que os testes normais passem, e eu possa entregar o teste

**Resposta (resumo):** Restaurou o código original, colocou uma trava no teste que tinha travado e repetiu a verificação numa cópia do projeto, para não arriscar o código. Rodou a suíte: 41 testes passando.

**18.** (17:40 UTC)

> ok, complete o arquivo 3, e escreva o readme para a entrega

**Resposta (resumo):** Completou o `03-implementando.md` (resumo, armadilhas e limitações) e reescreveu o README para a entrega. Avisou que o README tinha sido escrito por ela e que eu precisava ler e conseguir defender cada decisão.



**19.** (18:02 UTC)

> ok, tudo segue o enunciado, certo? posso entregar?

**Resposta (resumo):** Conferiu cada requisito do enunciado e rodou o código contra a API Python real: tudo certo. Avisou que ainda faltava commitar o README e a pasta `docs/estudo/`, e testou o build do Docker.

**20.** (18:11 UTC)

<details><summary>saída do terminal que colei</summary>

```text
@JudyFaria ➜ /workspaces/selection-test (master) $ docker compose up --build
[+] Building 1.3s (27/27) FINISHED                                                                                                            
 => [internal] load local bake definitions                                                                                               0.0s
 => => reading from stdin 1.04kB                                                                                                         0.0s
 => [graphql-backend internal] load build definition from Dockerfile                                                                     0.0s
 => => transferring dockerfile: 266B                                                                                                     0.0s
 => [rest-api internal] load build definition from Dockerfile                                                                            0.0s
 => => transferring dockerfile: 129B                                                                                                     0.0s
 => [graphql-backend internal] load metadata for docker.io/library/eclipse-temurin:17-jre                                                0.3s
 => [graphql-backend internal] load metadata for docker.io/library/gradle:8.14.3-jdk17                                                   0.3s
 => [rest-api internal] load metadata for docker.io/library/python:3.13-slim                                                             0.3s
 => [auth] library/eclipse-temurin:pull token for registry-1.docker.io                                                                   0.0s
 => [auth] library/gradle:pull token for registry-1.docker.io                                                                            0.0s
 => [auth] library/python:pull token for registry-1.docker.io                                                                            0.0s
 => [rest-api internal] load .dockerignore                                                                                               0.0s
 => => transferring context: 67B                                                                                                         0.0s
 => [graphql-backend internal] load .dockerignore                                                                                        0.0s
 => => transferring context: 54B                                                                                                         0.0s
 => [rest-api 1/3] FROM docker.io/library/python:3.13-slim@sha256:168d3a5d10f2152f8e8d77b6843ac82c22a846cfefeef7afdf9aa630404e82a7       0.1s
 => => resolve docker.io/library/python:3.13-slim@sha256:168d3a5d10f2152f8e8d77b6843ac82c22a846cfefeef7afdf9aa630404e82a7                0.1s
 => [rest-api internal] load build context                                                                                               0.0s
 => => transferring context: 31B                                                                                                         0.0s
 => [graphql-backend build 1/4] FROM docker.io/library/gradle:8.14.3-jdk17@sha256:ce50078d456e497bc86b76d386503e84aa45416d85069ad66bc07  0.1s
 => => resolve docker.io/library/gradle:8.14.3-jdk17@sha256:ce50078d456e497bc86b76d386503e84aa45416d85069ad66bc072bf07566b25             0.1s
 => [graphql-backend stage-1 1/3] FROM docker.io/library/eclipse-temurin:17-jre@sha256:d5ba8a33c5ed157816c148ec3010926438430d197cd43532  0.1s
 => => resolve docker.io/library/eclipse-temurin:17-jre@sha256:d5ba8a33c5ed157816c148ec3010926438430d197cd435324c9ef17fd86df75f          0.1s
 => [graphql-backend internal] load build context                                                                                        0.2s
 => => transferring context: 2.67kB                                                                                                      0.2s
 => CACHED [rest-api 2/3] WORKDIR /app                                                                                                   0.0s
 => CACHED [rest-api 3/3] COPY server.py .                                                                                               0.0s
 => [rest-api] exporting to image                                                                                                        0.4s
 => => exporting layers                                                                                                                  0.0s
 => => exporting manifest sha256:ed91ed8b85533b936c83a163196605cf0938f54d399ce9046e16dad75c501326                                        0.0s
 => => exporting config sha256:c8d1d405e3d5bfb454d26a72e848de06b06e0089a3f0be17d773b714f6e7c84b                                          0.0s
 => => exporting attestation manifest sha256:3d3842b42f5613a5ed2f74157dbebd214aed3a9da9b8e97fe7957e2c46a52a67                            0.1s
 => => exporting manifest list sha256:1f3ad9ca26320ef0961019460efc470cad62edc86ca4c7d76a1830ef5b8bb77d                                   0.0s
 => => naming to docker.io/library/selection-test-rest-api:latest                                                                        0.0s
 => => unpacking to docker.io/library/selection-test-rest-api:latest                                                                     0.0s
 => CACHED [graphql-backend stage-1 2/3] WORKDIR /app                                                                                    0.0s
 => CACHED [graphql-backend build 2/4] WORKDIR /app                                                                                      0.0s
 => CACHED [graphql-backend build 3/4] COPY . .                                                                                          0.0s
 => CACHED [graphql-backend build 4/4] RUN gradle bootJar --no-daemon                                                                    0.0s
 => CACHED [graphql-backend stage-1 3/3] COPY --from=build /app/build/libs/*.jar app.jar                                                 0.0s
 => [graphql-backend] exporting to image                                                                                                 0.2s
 => => exporting layers                                                                                                                  0.0s
 => => exporting manifest sha256:30edc052bc19aedf632bb499153c88ab3842ba40ada29a60923d143e5a9851f5                                        0.0s
 => => exporting config sha256:ad8ac32e30c7ffcb99028e6d790e214db07c84e399191befd83f49c5fe89f97a                                          0.0s
 => => exporting attestation manifest sha256:4a3258d2511eba377954b7209d18783e7618b6a5516734aedced1f00cf55e335                            0.0s
 => => exporting manifest list sha256:79967dc010983d0f0ab38c9872dbba8e48eca10679cee0c2c7b08382a6395ffd                                   0.0s
 => => naming to docker.io/library/selection-test-graphql-backend:latest                                                                 0.0s
 => => unpacking to docker.io/library/selection-test-graphql-backend:latest                                                              0.0s
 => [rest-api] resolving provenance for metadata file                                                                                    0.0s
 => [graphql-backend] resolving provenance for metadata file                                                                             0.0s
[+] up 5/5
 ✔ Image selection-test-rest-api              Built                                                                                       1.4s
 ✔ Image selection-test-graphql-backend       Built                                                                                       1.4s
 ✔ Network selection-test_default             Created                                                                                     0.1s
 ✔ Container selection-test-rest-api-1        Created                                                                                     0.1s
 ✔ Container selection-test-graphql-backend-1 Created                                                                                     0.1s
Attaching to graphql-backend-1, rest-api-1
Error response from daemon: failed to set up container networking: driver failed programming external connectivity on endpoint selection-test-rest-api-1 (05d76b806030b94921fdecf9cc5f7cb8957dfba53cd2b18db0424bb69ecc1e1b): failed to bind host port 0.0.0.0:8000/tcp: address already in use
@JudyFaria ➜ /workspaces/selection-test (master) $
```

</details>

**Resposta (resumo):** O `docker compose up` tinha falhado porque a porta 8000 estava ocupada por um servidor que a própria IA deixou rodando. Ela encerrou esse processo e confirmou que a query funciona pelo Docker.

**21.** (18:13 UTC)

> eu commitei, verifique novamenrte

**Resposta (resumo):** Conferiu o meu commit e achou um link quebrado: eu tinha renomeado o PDF para `anotacoes.pdf`. Corrigiu o link e me passou os comandos para commitar.

