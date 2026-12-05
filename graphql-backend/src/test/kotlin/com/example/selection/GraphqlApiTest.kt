package com.example.selection

import com.jayway.jsonpath.TypeRef
import com.netflix.graphql.dgs.DgsQueryExecutor
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource

/** Testa a query inteira pelo DGS: schema, padrões, nomes dos campos e tipos de erro. */
@SpringBootTest
class GraphqlApiTest {
    @Autowired
    lateinit var dgs: DgsQueryExecutor

    @BeforeEach
    fun reset() {
        rest.requests.clear()
        rest.failWithServerError = false
    }

    private fun ids(query: String): List<String> =
        dgs.executeAndExtractJsonPathAsObject(query, "data.platformPhotos.items[*].id", object : TypeRef<List<String>>() {})

    private fun errorType(query: String): String? {
        val result = dgs.execute(query)
        assertEquals(1, result.errors.size, "esperava exatamente 1 erro: ${result.errors}")
        return result.errors[0].extensions?.get("errorType")?.toString()
    }

    @Test
    fun `sem offset e limit usa os padroes 0 e 50`() {
        val page = dgs.executeAndExtractJsonPath<Map<String, Any>>(
            "{ platformPhotos(platformId: 1) { offset limit total hasNextPage items { id } } }",
            "data.platformPhotos",
        )

        assertEquals(0, page["offset"])
        assertEquals(50, page["limit"])
        assertEquals(80_000, page["total"])
        assertEquals(true, page["hasNextPage"])
        assertEquals(50, (page["items"] as List<*>).size)
    }

    @Test
    fun `expoe todos os campos da foto`() {
        val photo = dgs.executeAndExtractJsonPath<Map<String, Any>>(
            "{ platformPhotos(platformId: 1, limit: 1) { items { id moduleId name url } } }",
            "data.platformPhotos.items[0]",
        )

        assertEquals(mapOf("id" to "1", "moduleId" to "1", "name" to "Foto 0001", "url" to "https://example.com/m1/p1"), photo)
    }

    @Test
    fun `pagina que cruza a fronteira entre modulos`() {
        val result = ids("{ platformPhotos(platformId: 1, offset: 1990, limit: 30) { items { id } } }")

        assertEquals((1991..2020).map { it.toString() }, result)
    }

    @Test
    fun `aceita platformId como variavel`() {
        val result = dgs.executeAndExtractJsonPath<List<String>>(
            "query(${'$'}p: ID!) { platformPhotos(platformId: ${'$'}p, limit: 2) { items { id } } }",
            "data.platformPhotos.items[*].id",
            mapOf("p" to "2"),
        )

        assertEquals(listOf("80001", "80002"), result)
    }

    @Test
    fun `offset alem do total devolve pagina vazia e nao erro`() {
        val result = dgs.execute("{ platformPhotos(platformId: 1, offset: 80000) { items { id } total hasNextPage } }")

        assertTrue(result.errors.isEmpty())
        val data = result.getData<Map<String, Map<String, Any>>>()["platformPhotos"]!!
        assertEquals(emptyList<Any>(), data["items"])
        assertEquals(false, data["hasNextPage"])
    }

    @Test
    fun `limite fora da faixa devolve BAD_REQUEST`() {
        assertEquals("BAD_REQUEST", errorType("{ platformPhotos(platformId: 1, limit: 201) { total } }"))
        assertEquals("BAD_REQUEST", errorType("{ platformPhotos(platformId: 1, limit: 0) { total } }"))
    }

    @Test
    fun `offset negativo devolve BAD_REQUEST`() {
        assertEquals("BAD_REQUEST", errorType("{ platformPhotos(platformId: 1, offset: -1) { total } }"))
    }

    @Test
    fun `platformId nao numerico devolve BAD_REQUEST e nao vaza excecao interna`() {
        val result = dgs.execute("{ platformPhotos(platformId: \"abc\") { total } }")

        assertEquals("BAD_REQUEST", result.errors.single().extensions["errorType"].toString())
        assertFalse(result.errors.single().message.contains("Exception"))
    }

    @Test
    fun `plataforma inexistente devolve NOT_FOUND`() {
        assertEquals("NOT_FOUND", errorType("{ platformPhotos(platformId: 41) { total } }"))
    }

    @Test
    fun `falha da REST devolve UNAVAILABLE`() {
        rest.failWithServerError = true

        assertEquals("UNAVAILABLE", errorType("{ platformPhotos(platformId: 1) { total } }"))
    }

    companion object {
        private val rest = FakeRestApi()

        @JvmStatic
        @DynamicPropertySource
        fun restApiUrl(registry: DynamicPropertyRegistry) {
            registry.add("rest-api.base-url") { rest.baseUrl }
        }

        @JvmStatic
        @AfterAll
        fun stopRest() = rest.close()
    }
}
