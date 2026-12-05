# Passo 1 — Entendendo os conceitos

São três partes: **GraphQL**, **DGS** e o **cálculo de paginação** (o coração do desafio).

---

## 1. O que é GraphQL

Na **API REST**, cada endereço (URL) devolve um tipo de dado. A API Python deste projeto é assim:

```
GET /platforms                           → lista de plataformas
GET /platforms/1/modules                 → módulos da plataforma 1
GET /modules/1/photos?offset=0&limit=50  → fotos do módulo 1
```

**GraphQL** é outro jeito de fazer uma API. Em vez de vários endereços, existe **um só** (`/graphql`). O cliente manda uma "pergunta" (query) dizendo exatamente o que quer:

```graphql
query {
  platformPhotos(platformId: 1, offset: 1990, limit: 30) {
    items { id name url }
    total
    hasNextPage
  }
}
```

E recebe um JSON com o mesmo formato da pergunta. Duas peças importam:

- **Schema**: o "contrato" que declara quais queries existem e quais tipos elas devolvem (`Photo`, `PhotoPage` etc.). Fica num arquivo `.graphqls`.
- **Resolver**: a função em Kotlin que é chamada quando alguém faz aquela query. É ela que busca os dados.

> O nome `platformPhotos` é só um exemplo. **Escolher bons nomes faz parte da avaliação.**

---

## 2. O que é o DGS

O **DGS** é uma biblioteca da Netflix que liga o GraphQL ao Spring Boot (o framework Kotlin/Java do projeto). Na prática, ele:

1. Lê o seu arquivo de schema.
2. Encontra a função Kotlin marcada com uma anotação, como `@DgsQuery`, e a chama quando a query chega.
3. Cria a página `/graphiql`, onde dá para testar queries no navegador.

Fluxo do projeto:

```
Cliente → /graphql → DGS → seu resolver (Kotlin) → RestApiClient → API Python
```

O `RestApiClient` **já está pronto** no projeto (`graphql-backend/src/main/kotlin/com/example/selection/RestApiClient.kt`). Você não precisa escrever a parte de HTTP.

---

## 3. O cálculo de paginação

**O problema:** a API REST só sabe paginar **dentro de um módulo** (2.000 fotos). O cliente do GraphQL quer paginar sobre **as 80.000 fotos da plataforma**, como se fosse uma lista só.

Imagine as 80.000 fotos enfileiradas:

```
posição global:  0 ............ 1999 | 2000 .......... 3999 | ... | 78000 ...... 79999
                 └── 1º módulo ─────┘ └── 2º módulo ──────┘       └── 40º módulo ──┘
```

Para transformar uma **posição global** em "qual módulo + qual posição dentro dele", bastam duas contas:

```
índice do módulo   = offset / 2000   (divisão inteira; 0 = 1º módulo)
posição no módulo  = offset % 2000   (resto da divisão)
```

Depois:

1. Pegue o que der desse módulo: `min(limit, 2000 - posição no módulo)`.
2. Se ainda faltar foto, pegue o restante do **próximo** módulo, a partir da posição 0.

Como o limite máximo é 200 e cada módulo tem 2.000 fotos, **uma página nunca atravessa mais de 2 módulos**. Por isso bastam no máximo 2 chamadas de fotos à API REST, e não 40. É assim que se cumpre o requisito de "evitar carregar as 80.000 fotos".

### Os 4 casos do enunciado

| Offset, limite | Módulo | Posição | O que acontece |
|---|---|---|---|
| 0, 50 | 1º (0 / 2000 = 0) | 0 | 50 fotos do 1º módulo |
| 1990, 30 | 1º (1990 / 2000 = 0) | 1990 | 10 fotos do 1º (1990–1999) + 20 do 2º (0–19) |
| 79990, 50 | 40º (79990 / 2000 = 39) | 1990 | 10 fotos do 40º. Não existe 41º, então para aí |
| 80000, 50 | 80000 / 2000 = 40 → **não existe** | — | página vazia |

### Detalhe importante: IDs dos módulos

Os **IDs** dos módulos são globais. Os da plataforma 1 são 1 a 40, os da plataforma 2 são 41 a 80, e assim por diante. Então o "1º módulo" da plataforma 2 tem ID **41**.

A forma segura de descobrir os IDs é chamar `/platforms/{id}/modules`, que devolve a lista de módulos em ordem. Essa chamada também diz se a plataforma existe: se não existir, a API responde **404** e você devolve um erro claro.

---

## Teste rápido

Plataforma **1**, **offset 3995** e **limite 10**:

1. Em qual módulo começa, e em qual posição dentro dele?
2. Quantas fotos vêm de cada módulo?
3. Quantas chamadas REST são feitas no total, contando a de módulos?

<details>
<summary>Ver resposta (tente antes!)</summary>

1. `3995 / 2000 = 1` → **2º módulo** (ID 2 na plataforma 1). `3995 % 2000 = 1995` → **posição 1995**.
2. Do 2º módulo cabem `2000 - 1995 = 5` fotos (posições 1995–1999). Faltam 5, que vêm do **3º módulo** (posições 0–4).
3. **3 chamadas:** 1 para `/platforms/1/modules` + 2 para fotos (módulo 2 e módulo 3).

</details>

---

## Próximos passos

1. ~~Entender os conceitos~~ ✅
2. Rodar o projeto como está, para ver a API REST respondendo
3. Implementar em etapas pequenas: schema → resolver → lógica de paginação → erros → testes
4. Escrever o README com suas palavras, explicando as decisões
