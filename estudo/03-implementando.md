# Passo 3 — Implementando em etapas

Plano: **schema → resolver → paginação entre módulos → erros → testes**.

Estado atual: **passo 3 concluído** (as 5 etapas). 

---

## Etapa 1 — Schema

Arquivo: `graphql-backend/src/main/resources/schema/schema.graphqls`

```graphql
platformPhotos(platformId: ID!, offset: Int = 0, limit: Int = 50): PhotoPage!
```

- `PhotoPage` tem `items`, `total`, `offset`, `limit`, `hasNextPage`.
- `Photo` tem `id`, `moduleId`, `name`, `url`.
- Os padrões (0 e 50) ficam no schema. A validação de faixa (offset >= 0, limit 1..200) **não** cabe no schema e vai para o resolver.
- `hasNextPage` (e não `hasMore`) porque o cliente enxerga a plataforma inteira, não um módulo.

> ⚠️ **Armadilha encontrada:** o DGS procura schemas em `classpath:schema/` (**singular**) por padrão. O projeto veio com uma pasta `graphql/`, e com ela o erro é `Parent type Query not found`. Renomeamos a pasta para `schema/`, então não precisa de configuração no `application.yml`. (Com `schemas`, no plural, também não funcionaria.)
> O teste `ApplicationTest` não pega esse problema enquanto não existe nenhum resolver.

---

## Etapa 2 — Resolver

Arquivo: `graphql-backend/src/main/kotlin/com/example/selection/PlatformPhotosDataFetcher.kt`

- `@DgsComponent` marca a classe; `@DgsQuery` liga o método `platformPhotos` à query de mesmo nome; `@InputArgument` recebe os argumentos.
- Calcula `offset / 2000` (módulo) e `offset % 2000` (posição) para achar onde a página começa.

---

## Etapa 3 — Paginação cruzando módulos

Mesmo arquivo do resolver. A lógica é um laço:

```kotlin
var moduleIndex = offset / 2000
var positionInModule = offset % 2000
while (items.size < limit && moduleIndex < modules.size) {
    val page = restApi.photos(modules[moduleIndex].id, positionInModule, limit - items.size)
    items += page.items
    moduleIndex++
    positionInModule = 0      // o próximo módulo começa do início
}
```

- Pede ao módulo só o que **falta** (`limit - items.size`). No módulo seguinte, começa na posição 0.
- O laço para quando juntou `limit` fotos **ou** quando acabaram os módulos. Isso resolve sozinho o offset 79990 (não existe 41º módulo) e o offset 80000 (o laço nem entra: página vazia, sem nenhuma chamada de fotos).
- Como `limit <= 200 < 2000`, o laço roda **no máximo 2 vezes**. Total de chamadas REST: 1 (módulos) + até 2 (fotos).
- `hasNextPage = offset + items.size < total`.

Prova nos logs da REST (plataforma 2, offset 1990, limite 30):

```
GET /platforms/2/modules
GET /modules/41/photos?offset=1990&limit=30    ← pede 30, vêm 10
GET /modules/42/photos?offset=0&limit=20       ← completa com 20
```

Resultados verificados:

| Plataforma, offset, limite | Resultado |
|---|---|
| 1, 0, 50 | 50 do módulo 1 |
| 1, 1990, 30 | 10 do módulo 1 + 20 do módulo 2 (ids 1991..2020) |
| 1, 3995, 10 | 5 do módulo 2 + 5 do módulo 3 (resposta do teste rápido do passo 1) |
| 1, 79990, 50 | 10 do módulo 40, `hasNextPage` false |
| 1, 80000 | vazia, `hasNextPage` false |
| 2, 1990, 30 | 10 do módulo 41 + 20 do módulo 42 |

---

## Etapa 4 — Erros

Mesmo arquivo do resolver. Cada tipo de erro tem um `errorType` próprio, para o cliente decidir o que fazer sem ler a mensagem:

| Situação | `errorType` | Mensagem |
|---|---|---|
| `offset` negativo | `BAD_REQUEST` | `offset deve ser um inteiro >= 0, mas foi -1` |
| `limit` fora de 1..200 | `BAD_REQUEST` | `limit deve estar entre 1 e 200, mas foi 201` |
| `platformId` não numérico | `BAD_REQUEST` | `platformId deve ser um número, mas foi "abc"` |
| plataforma inexistente (404 da REST) | `NOT_FOUND` | `Plataforma 41 não encontrada` |
| REST fora do ar, timeout ou 5xx | `UNAVAILABLE` | `Serviço de fotos indisponível. Tente novamente mais tarde.` |
| `offset` maior que o inteiro de 32 bits | `BAD_REQUEST` | erro de validação do próprio GraphQL (tipo `Int`) |

Como foi feito:
- `DgsBadRequestException` e `DgsEntityNotFoundException` já vêm no DGS e definem o `errorType`.
- `RestApiUnavailableException` é nossa (herda de `DgsException` com `ErrorType.UNAVAILABLE`). A mensagem é genérica **de propósito**: a causa técnica (URL, stack) fica só no log, não vai para o cliente.
- A função `callRestApi { ... }` embrulha toda chamada à REST: qualquer `RestClientException` vira `RestApiUnavailableException`. Já o 404 de `modules` é capturado **antes**, para virar `NOT_FOUND`.
- Offset além do total **não é erro**: devolve página vazia (requisito do desafio).

> ⚠️ **Armadilha encontrada:** com `platformId: Long` no resolver, um valor como `"abc"` falhava na conversão **antes** do nosso código, e saía como erro `INTERNAL` com o texto cru da exceção do Spring (`ConversionFailedException ...`). Solução: receber o ID como `String` (o tipo `ID` do GraphQL é texto mesmo) e converter com `toLongOrNull()`, lançando `BAD_REQUEST`.

> 💡 Para simular a REST fora do ar sem derrubar a sua, suba uma segunda instância apontando para uma porta vazia:
> `SERVER_PORT=8082 REST_API_BASE_URL=http://localhost:9 ./gradlew bootRun`

Teste manual (no `curl`, as aspas dentro do JSON precisam de `\"`):

```bash
q '{"query":"{ platformPhotos(platformId:1, limit:201){ items{id} } }"}'
q '{"query":"{ platformPhotos(platformId:41){ items{id} } }"}'
q '{"query":"{ platformPhotos(platformId:\"abc\"){ items{id} } }"}'
```

---

## Etapa 5 — Testes automatizados

Arquivos em `graphql-backend/src/test/kotlin/com/example/selection/`:

| Arquivo | O que faz |
|---|---|
| `FakeRestApi.kt` | Servidor HTTP falso que imita a REST real (40 plataformas, 40 módulos, 2.000 fotos, IDs globais). Guarda cada requisição recebida e pode simular erro 500. |
| `PlatformPhotosDataFetcherTest.kt` | 29 testes chamando o resolver direto: paginação, contagem de chamadas REST e erros. |
| `GraphqlApiTest.kt` | 10 testes pela query inteira (DGS + schema): padrões, campos, e o `errorType` de cada erro. |

Rodar (na pasta `graphql-backend`):

```bash
export JAVA_HOME=/usr/local/sdkman/candidates/java/21.0.13.0+2-ms
./gradlew test
```

**Não precisa subir a API Python:** os testes usam o servidor falso. Resultado: 41 testes (os 2 antigos + 39 novos), todos passando.

O que está coberto:
- Os 4 casos do enunciado (0/50, 1990/30, 79990/50, 80000) e mais: offset 3995, plataforma 2 (módulos 41 e 42), página que termina exatamente no fim de um módulo, `hasNextPage` na última página e uma foto antes.
- **Paginar tudo de ponta a ponta** com `limit: 200`: 400 páginas, 80.000 fotos, sem repetir nem pular nenhuma.
- **Chamadas REST:** dentro de um módulo são 2 (módulos + fotos); cruzando a fronteira são 3, e a segunda busca pede só o que falta (`limit=20`); offset 80000 não busca fotos.
- **Erros:** limites e offsets inválidos (nenhuma chamada à REST), `platformId` não numérico, plataforma inexistente, REST com 500 e REST fora do ar. Para o 500, o teste confere que a mensagem não vaza a URL.

### Os testes realmente pegam bugs?

Para ter certeza, quebrei o código de propósito (numa cópia) e os testes falharam, como deveriam:

| Bug introduzido | Testes que falharam |
|---|---|
| não zerar a posição ao entrar no módulo seguinte | 5 |
| aceitar `limit` 201 | 2 |
| `hasNextPage` com `<=` em vez de `<` | 4 |

> ⚠️ **Armadilha encontrada:** meu teste de "paginar do início ao fim" usava um laço `do { ... } while (hasNextPage)`. Com o bug do `<=`, `hasNextPage` nunca ficava falso e o teste **rodava para sempre**. Corrigi com uma trava de 400 páginas: agora o bug aparece como falha com mensagem clara. Vale lembrar disso ao escrever laços em testes.

> 💡 O `GraphqlApiTest` usa `@DynamicPropertySource` para apontar `rest-api.base-url` para o servidor falso. Assim o Spring sobe de verdade, com o schema real, mas sem depender da porta 8000.

---

## Como testar a versão atual

Três terminais.

**Terminal 1 — API REST**
```bash
python3 rest-api/server.py
```

**Terminal 2 — Kotlin** (pare antes qualquer servidor antigo com Ctrl+C: ele roda o código velho)
```bash
cd graphql-backend
export JAVA_HOME=/usr/local/sdkman/candidates/java/21.0.13.0+2-ms
./gradlew bootRun
```

**Terminal 3 — perguntas**
```bash
# alias para encurtar
q() { curl -s -X POST http://localhost:8080/graphql -H 'Content-Type: application/json' -d "$1"; echo; }
```

Ou, mais confortável: abra `http://localhost:8080/graphiql` no navegador e cole a query lá.

| Teste | Query | Esperado |
|---|---|---|
| Primeira página | `q '{"query":"{ platformPhotos(platformId:1, offset:0, limit:2){ items{id moduleId name} total offset limit hasNextPage } }"}'` | fotos 1 e 2, `moduleId` 1, `total` 80000, `hasNextPage` true |
| Padrões | `q '{"query":"{ platformPhotos(platformId:1){ items{id} limit } }"}'` | 50 itens, `limit` 50 |
| 2º módulo da plataforma 2 | `q '{"query":"{ platformPhotos(platformId:2, offset:2000, limit:2){ items{id moduleId} } }"}'` | `moduleId` **42** |
| Além do total | `q '{"query":"{ platformPhotos(platformId:1, offset:80000){ items{id} total hasNextPage } }"}'` | `items` vazio, `hasNextPage` false |
| Fronteira | `q '{"query":"{ platformPhotos(platformId:1, offset:1990, limit:30){ items{id moduleId} } }"}'` | **30** itens: 10 do módulo 1 + 20 do módulo 2 |

O último teste é o caso da fronteira. Ele virou teste automatizado na etapa 5.

Também dá para rodar os testes existentes: `cd graphql-backend && ./gradlew test`.

---

## Resumo do passo 3

**Arquivos criados ou alterados**

| Arquivo | O que é |
|---|---|
| `src/main/resources/schema/schema.graphqls` | schema (pasta `graphql/` renomeada para `schema/`) |
| `src/main/kotlin/.../PlatformPhotosDataFetcher.kt` | resolver, paginação e erros |
| `src/test/kotlin/.../FakeRestApi.kt` | REST falsa para os testes |
| `src/test/kotlin/.../PlatformPhotosDataFetcherTest.kt` | 29 testes do resolver |
| `src/test/kotlin/.../GraphqlApiTest.kt` | 10 testes da query completa |
| `src/test/kotlin/.../ApplicationTest.kt` | só o nome do teste foi atualizado |
|

**Armadilhas encontradas pelo caminho** 

1. **Java 25 não roda o Gradle 8.14.3**: usar JDK 21 (passo 2).
2. **O DGS procura o schema em `schema/`, não em `graphql/`**: sem isso, `Parent type Query not found`. E o teste de inicialização não pega o problema enquanto não há resolver.
3. **`platformId: Long` + valor `"abc"`** virava erro `INTERNAL` vazando o texto da exceção. Solução: receber `String` e converter na mão.
4. **Teste com laço `while (hasNextPage)`** rodava para sempre quando o código tinha bug. Solução: trava de 400 páginas.


**Limitações assumidas (e por quê)**

- `total = módulos × 2000` e a conta `offset / 2000` dependem de todo módulo ter exatamente 2.000 fotos. O enunciado garante isso, e evita chamadas REST a mais.
- Se a REST ficar lenta, vale o timeout do `RestApiClient` (5 s para conectar, 10 s para ler), e o cliente recebe `UNAVAILABLE`. Não há retentativa automática.

## Etapas

- [x] 1. Schema
- [x] 2. Resolver
- [x] 3. Paginação cruzando módulos (no máximo 2 chamadas de fotos)
- [x] 4. Erros: parâmetros inválidos, plataforma inexistente (404), falha da REST
- [x] 5. Testes automatizados

## Plano geral

1. ~~Entender os conceitos~~ ✅
2. ~~Rodar o projeto como está~~ ✅
3. ~~Implementar em etapas pequenas~~ ✅
4. Escrever o README 
