package com.example.selection

import com.netflix.graphql.dgs.exceptions.DgsBadRequestException
import com.netflix.graphql.dgs.exceptions.DgsEntityNotFoundException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** Testa a lógica de paginação chamando o resolver direto, com uma REST falsa no lugar da real. */
class PlatformPhotosDataFetcherTest {
    private lateinit var rest: FakeRestApi
    private lateinit var fetcher: PlatformPhotosDataFetcher

    @BeforeEach
    fun setUp() {
        rest = FakeRestApi()
        fetcher = PlatformPhotosDataFetcher(RestApiClient(rest.baseUrl))
    }

    @AfterEach
    fun tearDown() = rest.close()

    private fun page(platformId: String = "1", offset: Int = 0, limit: Int = 50) =
        fetcher.platformPhotos(platformId, offset, limit)

    private fun PlatformPhotoPage.ids() = items.map { it.id }

    // ---- Os 4 casos do enunciado ----

    @Test
    fun `offset 0 limite 50 devolve 50 fotos do primeiro modulo`() {
        val result = page(offset = 0, limit = 50)

        assertEquals((1L..50L).toList(), result.ids())
        assertTrue(result.items.all { it.moduleId == 1L })
        assertEquals(80_000, result.total)
        assertEquals(0, result.offset)
        assertEquals(50, result.limit)
        assertTrue(result.hasNextPage)
    }

    @Test
    fun `offset 1990 limite 30 cruza a fronteira com 10 do modulo 1 e 20 do modulo 2`() {
        val result = page(offset = 1990, limit = 30)

        assertEquals((1991L..2020L).toList(), result.ids())
        assertEquals(10, result.items.count { it.moduleId == 1L })
        assertEquals(20, result.items.count { it.moduleId == 2L })
        assertTrue(result.hasNextPage)
    }

    @Test
    fun `offset 79990 limite 50 devolve as ultimas 10 fotos da plataforma`() {
        val result = page(offset = 79_990, limit = 50)

        assertEquals((79_991L..80_000L).toList(), result.ids())
        assertTrue(result.items.all { it.moduleId == 40L })
        assertFalse(result.hasNextPage)
    }

    @Test
    fun `offset 80000 devolve pagina vazia sem buscar fotos`() {
        val result = page(offset = 80_000)

        assertTrue(result.items.isEmpty())
        assertEquals(80_000, result.total)
        assertFalse(result.hasNextPage)
        assertTrue(rest.photoRequests.isEmpty(), "não deveria buscar fotos: ${rest.photoRequests}")
    }

    @Test
    fun `offset muito alem do total tambem devolve pagina vazia`() {
        val result = page(offset = 1_000_000)

        assertTrue(result.items.isEmpty())
        assertFalse(result.hasNextPage)
    }

    // ---- Outras situações de paginação ----

    @Test
    fun `plataforma 2 comeca no modulo de ID 41`() {
        val result = page(platformId = "2", offset = 0, limit = 3)

        assertEquals(listOf(80_001L, 80_002L, 80_003L), result.ids())
        assertTrue(result.items.all { it.moduleId == 41L })
    }

    @Test
    fun `pagina que cruza modulos na plataforma 2 usa os IDs globais 41 e 42`() {
        val result = page(platformId = "2", offset = 1990, limit = 30)

        assertEquals(10, result.items.count { it.moduleId == 41L })
        assertEquals(20, result.items.count { it.moduleId == 42L })
    }

    @Test
    fun `offset 3995 limite 10 pega 5 do modulo 2 e 5 do modulo 3`() {
        val result = page(offset = 3995, limit = 10)

        assertEquals(5, result.items.count { it.moduleId == 2L })
        assertEquals(5, result.items.count { it.moduleId == 3L })
        assertEquals((3996L..4005L).toList(), result.ids())
    }

    @Test
    fun `pagina que termina exatamente no fim do modulo nao busca o proximo`() {
        val result = page(offset = 1950, limit = 50)

        assertEquals((1951L..2000L).toList(), result.ids())
        assertEquals(1, rest.photoRequests.size)
    }

    @Test
    fun `hasNextPage e falso na ultima pagina exata e verdadeiro uma foto antes`() {
        assertFalse(page(offset = 79_950, limit = 50).hasNextPage)
        assertTrue(page(offset = 79_949, limit = 50).hasNextPage)
    }

    @Test
    fun `paginar do inicio ao fim com o mesmo limite devolve todas as fotos sem repetir nem pular`() {
        val seen = mutableListOf<Long>()
        var offset = 0
        var pages = 0
        do {
            val result = page(offset = offset, limit = 200)
            seen += result.ids()
            offset += result.items.size
            // trava de segurança: 80.000 / 200 = 400 páginas. Se passar disso, hasNextPage está errado.
            assertTrue(++pages <= 400, "hasNextPage nunca ficou falso")
        } while (result.hasNextPage)

        assertEquals(400, pages)
        assertEquals((1L..80_000L).toList(), seen)
    }

    // ---- Quantidade de chamadas REST ----

    @Test
    fun `pagina dentro de um modulo faz 2 chamadas REST`() {
        page(offset = 0, limit = 50)

        assertEquals(
            listOf("/platforms/1/modules", "/modules/1/photos?offset=0&limit=50"),
            rest.requests,
        )
    }

    @Test
    fun `pagina que cruza modulos faz 3 chamadas REST pedindo so o que falta`() {
        page(platformId = "2", offset = 1990, limit = 30)

        assertEquals(
            listOf(
                "/platforms/2/modules",
                "/modules/41/photos?offset=1990&limit=30",
                "/modules/42/photos?offset=0&limit=20",
            ),
            rest.requests,
        )
    }

    @Test
    fun `limite maximo nunca passa de 2 chamadas de fotos`() {
        page(offset = 1900, limit = 200)

        assertEquals(2, rest.photoRequests.size)
    }

    // ---- Erros ----

    @ParameterizedTest
    @CsvSource("-1,50", "0,0", "0,-5", "0,201", "0,500")
    fun `offset ou limite invalidos viram BAD_REQUEST sem chamar a REST`(offset: Int, limit: Int) {
        assertThrows(DgsBadRequestException::class.java) { page(offset = offset, limit = limit) }
        assertTrue(rest.requests.isEmpty(), "não deveria chamar a REST: ${rest.requests}")
    }

    @ParameterizedTest
    @CsvSource("0,1", "0,200", "10,200")
    fun `limites validos nas bordas sao aceitos`(offset: Int, limit: Int) {
        assertEquals(limit, page(offset = offset, limit = limit).items.size)
    }

    @ParameterizedTest
    @CsvSource("abc", "1x", "''", "1.5")
    fun `platformId nao numerico vira BAD_REQUEST`(platformId: String) {
        assertThrows(DgsBadRequestException::class.java) { page(platformId = platformId) }
        assertTrue(rest.requests.isEmpty())
    }

    @Test
    fun `plataforma inexistente vira NOT_FOUND com o ID na mensagem`() {
        val error = assertThrows(DgsEntityNotFoundException::class.java) { page(platformId = "41") }

        assertTrue(error.message!!.contains("41"), error.message)
    }

    @Test
    fun `erro 500 da REST vira UNAVAILABLE sem vazar detalhes internos`() {
        rest.failWithServerError = true

        val error = assertThrows(RestApiUnavailableException::class.java) { page() }

        assertEquals("UNAVAILABLE", error.errorType.name)
        assertFalse(error.message!!.contains("127.0.0.1"), "a mensagem não deve expor a URL")
        assertFalse(error.message!!.contains("500"))
    }

    @Test
    fun `REST fora do ar vira UNAVAILABLE`() {
        rest.close()

        assertThrows(RestApiUnavailableException::class.java) { page() }
    }
}
