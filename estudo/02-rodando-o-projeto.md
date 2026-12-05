# Passo 2 — Rodando o projeto como está

Objetivo: ver os dois serviços funcionando **antes** de mudar qualquer código.

```
Cliente → :8080/graphql (Kotlin/DGS) → RestApiClient → :8000 (API Python)
```

---

## 1. Subir a API REST (terminal 1)

```bash
python3 rest-api/server.py
```

Fica rodando em `http://localhost:8000`.

## 2. Subir o backend Kotlin (terminal 2)

```bash
cd graphql-backend
export JAVA_HOME=/usr/local/sdkman/candidates/java/21.0.13.0+2-ms
./gradlew bootRun
```

Espere a linha `Started ApplicationKt in ... seconds`. Na primeira vez ele baixa Gradle e dependências, então demora.

> ⚠️ **Armadilha encontrada:** o Java padrão deste ambiente é o **25**, e o Gradle 8.14.3 não roda com ele. O erro é estranho: aparece só `What went wrong: 25.0.5.0.2`. A solução é apontar o `JAVA_HOME` para o **JDK 21**, que também está instalado. O README pede "JDK 17 ou superior", mas na prática o Java 25 é novo demais para essa versão do Gradle.

---

## 3. O que a API REST respondeu

```bash
curl http://localhost:8000/platforms
# 40 itens: {"id": 1, "name": "Plataforma 01"}, {"id": 2, "name": "Plataforma 02"}, ...

curl http://localhost:8000/platforms/2/modules
# 40 itens: {"id": 41, "name": "Módulo 01"}, {"id": 42, ...}
```

👉 Confirma o que vimos no passo 1: o **1º módulo da plataforma 2 tem ID 41**.

```bash
curl 'http://localhost:8000/modules/1/photos?offset=1998&limit=5'
```

Pedimos 5 fotos, mas vieram só **2** (as fotos 1999 e 2000), com `hasMore: false`. O módulo acabou. **É exatamente esse "resto" que o GraphQL vai ter que completar com o próximo módulo.**

Observe também: o `id` da foto começa em 1, mas o `offset` começa em 0. A foto do offset 1998 tem id 1999.

### Erros

| Chamada | Status | Resposta |
|---|---|---|
| `/platforms/41/modules` | 404 | `{"error": "Plataforma não encontrada"}` |
| `/modules/1/photos?limit=500` | 400 | `{"error": "offset deve ser inteiro >= 0; limit deve ser inteiro entre 1 e 200"}` |
| `/modules/1/photos?offset=2000` | 200 | página vazia, `hasMore: false` (**não** é erro) |

---

## 4. Testando o backend Kotlin

Aqui são **dois terminais**: um roda o servidor e o outro faz a pergunta.

### Terminal A: ligar o servidor

```bash
cd graphql-backend
export JAVA_HOME=/usr/local/sdkman/candidates/java/21.0.13.0+2-ms
./gradlew bootRun
```

Espere aparecer `Started ApplicationKt in ... seconds`. O terminal fica "travado", e isso é normal: o servidor está esperando requisições. Ele só mostra **logs**. A resposta das perguntas **não aparece aqui**. Para desligar, use **Ctrl+C**.

### Terminal B: fazer a pergunta

Abra outro terminal (botão `+` do painel) e rode:

```bash
curl -X POST http://localhost:8080/graphql -H 'Content-Type: application/json' -d '{"query":"{ __typename }"}'
```

A resposta aparece **logo abaixo, neste mesmo terminal B**:

```json
{"data":{"__typename":"Query"}}
```

### Por que não abrir no navegador, como a REST?

Quando você digita um endereço no navegador, ele faz um **GET**. A REST funciona com GET, então ali dá certo.

No GraphQL, a pergunta (query) vai **dentro do corpo** da requisição, com **POST**. O navegador não faz isso pela barra de endereço. Por isso usamos o `curl`:

| Parte do comando | O que faz |
|---|---|
| `-X POST` | usa o método POST |
| `http://localhost:8080/graphql` | o endereço único do GraphQL |
| `-H 'Content-Type: application/json'` | avisa que o corpo é JSON |
| `-d '{"query":"{ __typename }"}'` | o corpo, ou seja, a pergunta em si |

### O que a resposta significa

`__typename` é uma pergunta que **todo** servidor GraphQL sabe responder, mesmo sem nenhuma query criada. É como perguntar "você está vivo?". A resposta `"Query"` mostra que sim.

Agora tente algo que ainda não existe:

```bash
curl -X POST http://localhost:8080/graphql -H 'Content-Type: application/json' -d '{"query":"{ platforms { id } }"}'
```

Vem um **erro**, e isso é o esperado: a query `platforms` ainda não existe. No log do terminal A aparece `No schema files found`. Escrever esse schema é a nossa tarefa no passo 3.

> 💡 Depois que o schema existir, teremos a página `http://localhost:8080/graphiql`, onde dá para escrever queries direto no navegador, sem `curl`.

---

## Resumo

- ✅ REST na porta 8000, com os 3 endpoints e os erros documentados.
- ✅ Kotlin na porta 8080, iniciando sem schema.
- 📝 Usar JDK 21 (`JAVA_HOME`) para o Gradle.

## Próximos passos

1. ~~Entender os conceitos~~ ✅
2. ~~Rodar o projeto como está~~ ✅
3. Implementar em etapas pequenas: schema → resolver → lógica de paginação → erros → testes
4. Escrever o README com suas palavras, explicando as decisões
