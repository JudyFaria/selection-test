# Desafio backend — Kotlin, DGS e REST

Backend GraphQL (Kotlin + Netflix DGS) que expõe **uma única query**, `platformPhotos`, para paginar as 80.000 fotos de uma plataforma como se fossem uma lista só, consumindo a API REST fornecida. O enunciado está em [`docs/DESAFIO.md`](docs/DESAFIO.md).

## Executar localmente

Requisitos: Python 3.10+ e JDK 17 a 21. O Gradle Wrapper baixa o Gradle e as dependências na primeira execução.

> **Atenção ao Java:** o Gradle 8.14.3 usado aqui **não roda com o JDK 25**; o erro é pouco claro (`What went wrong: 25.0.5.0.2`). Se o seu Java padrão for o 25, aponte `JAVA_HOME` para um JDK 17–21 antes de rodar o Gradle.

Terminal 1 (API REST):

```bash
python3 rest-api/server.py
```

Terminal 2 (backend Kotlin):

```bash
cd graphql-backend
./gradlew bootRun
```

A REST roda em `http://localhost:8000` e o backend em `http://localhost:8080`. O endpoint é `POST /graphql`, e há o GraphiQL em `http://localhost:8080/graphiql` para testar no navegador. Variáveis de configuração: `PORT` (porta da REST), `SERVER_PORT` e `REST_API_BASE_URL` (backend Kotlin).

Com Docker Compose (não exige Python, Java nem Gradle no host):

```bash
docker compose up --build
```

## A query

```graphql
query {
  platformPhotos(platformId: 1, offset: 1990, limit: 30) {
    items { id moduleId name url }
    total
    offset
    limit
    hasNextPage
  }
}
```

| Argumento | Tipo | Regra |
| --- | --- | --- |
| `platformId` | `ID!` | número de uma plataforma existente (1 a 40) |
| `offset` | `Int` | inteiro >= 0. Padrão: `0` |
| `limit` | `Int` | de 1 a 200. Padrão: `50` |

Retorna um `PhotoPage`: `items` (as fotos da página), `total` (80.000 fotos da plataforma), `offset` e `limit` usados e `hasNextPage`. Para pedir a página seguinte, use `offset + limit`.

As fotos vêm ordenadas por ID do módulo e, dentro dele, por ID da foto, ambos crescentes. Um `offset` além do total devolve página vazia (não é erro).

Pelo `curl`, a query vai no corpo de um `POST`:

```bash
curl -X POST http://localhost:8080/graphql -H 'Content-Type: application/json' \
  -d '{"query":"{ platformPhotos(platformId:1, offset:1990, limit:30){ items{id moduleId} total hasNextPage } }"}'
```

Casos do enunciado (plataforma 1):

| `offset`, `limit` | Resultado |
| --- | --- |
| 0, 50 | 50 fotos do 1º módulo |
| 1990, 30 | 10 últimas do módulo 1 (ids 1991–2000) + 20 primeiras do módulo 2 (ids 2001–2020) |
| 79990, 50 | as últimas 10 fotos da plataforma; `hasNextPage: false` |
| 80000 | página vazia |

## Como a paginação funciona

A REST só pagina **dentro de um módulo** (2.000 fotos). O resolver transforma a posição global em módulo + posição:

```
índice do módulo  = offset / 2000      (divisão inteira)
posição no módulo = offset % 2000
```

1. Chama `/platforms/{id}/modules` uma vez, para obter os IDs reais dos módulos (os IDs são globais: o 1º módulo da plataforma 2 tem ID 41) e saber se a plataforma existe.
2. Pede ao módulo inicial só as fotos de que precisa.
3. Se ainda faltarem fotos, pede **apenas o que falta** ao módulo seguinte, a partir da posição 0.
4. Para quando juntou `limit` fotos ou quando os módulos acabaram.

Como `limit <= 200` e um módulo tem 2.000 fotos, uma página atravessa no máximo 2 módulos. Logo são, no máximo, **3 chamadas REST** (1 de módulos + 2 de fotos), e nunca as 80.000 fotos são carregadas. Um `offset` além do total não faz nenhuma chamada de fotos.

Exemplo, plataforma 2, `offset: 1990`, `limit: 30`:

```
GET /platforms/2/modules
GET /modules/41/photos?offset=1990&limit=30    → vêm 10
GET /modules/42/photos?offset=0&limit=20       → completa com 20
```

## Erros

Cada erro tem um `extensions.errorType` próprio, para o cliente decidir o que fazer sem depender do texto da mensagem.

| Situação | `errorType` | Mensagem |
| --- | --- | --- |
| `offset` negativo | `BAD_REQUEST` | `offset deve ser um inteiro >= 0, mas foi -1` |
| `limit` fora de 1..200 | `BAD_REQUEST` | `limit deve estar entre 1 e 200, mas foi 201` |
| `platformId` não numérico | `BAD_REQUEST` | `platformId deve ser um número, mas foi "abc"` |
| plataforma inexistente (404 da REST) | `NOT_FOUND` | `Plataforma 41 não encontrada` |
| REST fora do ar, timeout ou erro 5xx | `UNAVAILABLE` | `Serviço de fotos indisponível. Tente novamente mais tarde.` |

A validação de `offset`, `limit` e `platformId` acontece **antes** de qualquer chamada à REST. A mensagem de `UNAVAILABLE` é genérica de propósito, para não expor URL nem detalhes internos ao cliente; a causa técnica fica no log do servidor.

## Decisões de projeto

- **Nome `platformPhotos` e `hasNextPage`:** a query fala da plataforma, não do módulo. Por isso `hasNextPage` (visão do cliente GraphQL, sobre as 80.000 fotos) em vez do `hasMore` da REST (que é sobre um módulo).
- **`platformId` como `ID!`:** é a convenção do GraphQL para identificadores. No resolver chega como texto e é convertido com `toLongOrNull()`; assim um valor inválido vira `BAD_REQUEST` claro, em vez de um erro interno de conversão do Spring.
- **Padrões no schema:** `offset = 0` e `limit = 50` estão declarados no próprio schema. A faixa (`limit` 1..200) não é expressável em GraphQL, então é validada no resolver.
- **`total` sem chamada extra:** é `número de módulos × 2000`. Aproveita a garantia do enunciado (cada módulo tem exatamente 2.000 fotos) e evita uma chamada REST só para isso. Se os módulos tivessem tamanhos diferentes, esse cálculo (e a conta `offset / 2000`) precisaria mudar.
- **Todas as chamadas à REST passam por `callRestApi`:** qualquer falha do cliente vira `UNAVAILABLE`. O 404 do endpoint de módulos é tratado antes, para virar `NOT_FOUND`.
- **Pasta do schema:** o DGS procura schemas em `src/main/resources/schema/` (no singular) por padrão. O arquivo está em `schema/schema.graphqls`, sem necessidade de configuração extra.

## Testes

```bash
cd graphql-backend
./gradlew test
```

Não é preciso subir a API Python: os testes usam um servidor REST falso (`FakeRestApi`), que imita as regras da REST real e registra cada requisição. São 41 testes:

- `PlatformPhotosDataFetcherTest` (29): chama o resolver direto. Cobre os 4 casos do enunciado, a plataforma 2 (módulos 41 e 42), página que termina exatamente no fim de um módulo, `hasNextPage` na última página e uma foto antes, e a paginação de ponta a ponta (400 páginas de 200, as 80.000 fotos sem repetir nem pular). Confere também a **quantidade de chamadas REST** e cada erro, incluindo REST com 500 e fora do ar.
- `GraphqlApiTest` (10): executa a query completa pelo DGS, com o Spring e o schema reais. Cobre padrões, campos da foto, variáveis GraphQL e o `errorType` de cada erro.
- `RestApiClientTest` e `ApplicationTest`: já existiam (cliente HTTP e inicialização).

Testes da API REST (inalterados):

```bash
python3 -m unittest discover -s rest-api -v
```

## Contrato REST

Três endpoints de negócio, todos GET:

| Endpoint | Resposta |
| --- | --- |
| `/platforms` | Array com 40 plataformas: `id`, `name` |
| `/platforms/{platformId}/modules` | Array com 40 módulos: `id`, `name` |
| `/modules/{moduleId}/photos?offset=0&limit=50` | Página de fotos |

IDs das plataformas: 1 a 40. IDs de módulos são únicos globalmente: 1 a 1600. Os módulos da plataforma 1 são 1 a 40; os da plataforma 2 são 41 a 80, e assim por diante. Cada módulo tem exatamente 2.000 fotos; cada plataforma, 80.000. As fotos são geradas sob demanda, sem banco de dados, e as URLs apontam para imagens de exemplo do Picsum.

`offset` é inteiro >= 0; `limit`, inteiro de 1 a 200 (padrões 0 e 50). Offset >= 2000 retorna página vazia com `hasMore: false`. Parâmetros inválidos retornam 400; IDs inexistentes e rotas desconhecidas, 404, no formato `{"error": "mensagem"}`.

## Estrutura

- `rest-api/`: servidor e testes HTTP com a biblioteca padrão Python.
- `graphql-backend/`: aplicação Kotlin.
  - `src/main/resources/schema/schema.graphqls`: o schema GraphQL.
  - `PlatformPhotosDataFetcher.kt`: o resolver (`@DgsQuery`), com a paginação e o tratamento de erros.
  - `RestApiClient.kt`: cliente da REST (já fornecido), com timeout de conexão e leitura.
  - `src/test/`: os testes descritos acima.
- `docs/DESAFIO.md`: enunciado.
- `docs/estudo/`: material de estudo escrito durante o desafio (veja a seção "Material de estudo", no fim).
- `docs/prompts-ia.md`: os prompts usados com a IA.

Versões fixadas para o exercício ser reproduzível: Spring Boot 3.5.3, Kotlin 2.2.20, DGS 10.2.1 e Gradle 8.14.3. Referência: [documentação oficial do DGS](https://netflix.github.io/dgs/).

## Material de estudo

Usei IA (Claude Code) para entender os conceitos e apoiar a implementação. Os prompts que usei estão em [docs/prompts-ia.md](docs/prompts-ia.md).

Em [docs/estudo/](docs/estudo/) está o material de estudo. As anotações em PDF são minhas. Os arquivos `.md` foram escritos pela IA a meu pedido, um por etapa, para eu consultar depois:

| Arquivo | Conteúdo |
| --- | --- |
| [anotacoes.pdf](docs/estudo/anotacoes.pdf) | Anotações feitas para entender o problema antes de implementar. Foram mantidas como escritas durante o estudo. |
| [01-conceitos.md](docs/estudo/01-conceitos.md) | GraphQL, DGS e o cálculo de paginação entre módulos. |
| [02-rodando-o-projeto.md](docs/estudo/02-rodando-o-projeto.md) | Como subir a REST e o backend Kotlin antes de mudar código, e a armadilha do Java 25 com o Gradle. |
| [03-implementando.md](docs/estudo/03-implementando.md) | A implementação em etapas (schema, resolver, paginação, erros e testes), com as armadilhas encontradas. |

Errata das anotações: a página de testes é `/graphiql` (não `/graphql`), e os nomes corretos são `@DgsComponent`, `@DgsQuery` e `String`.
