package com.example.selection

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Servidor HTTP falso que imita a API REST real (mesmas regras do rest-api/server.py):
 * 40 plataformas, 40 módulos por plataforma, 2.000 fotos por módulo, IDs globais.
 * Registra cada requisição para os testes conferirem quantas chamadas foram feitas.
 */
class FakeRestApi : AutoCloseable {
    /** Cada requisição recebida, como "/modules/1/photos?offset=1990&limit=30". */
    val requests = CopyOnWriteArrayList<String>()

    /** Quando true, toda requisição responde 500, simulando a REST com defeito. */
    @Volatile
    var failWithServerError = false

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val uri = exchange.requestURI
            requests += uri.toString()
            val (status, json) = if (failWithServerError) 500 to """{"error":"falha simulada"}""" else route(uri.path, uri.query)
            val bytes = json.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }

    val baseUrl get() = "http://127.0.0.1:${server.address.port}"

    /** Chamadas feitas às fotos de módulos (ignora a de listagem de módulos). */
    val photoRequests get() = requests.filter { it.startsWith("/modules/") }

    private fun route(path: String, query: String?): Pair<Int, String> {
        val parts = path.trim('/').split('/')
        return when {
            parts.size == 3 && parts[0] == "platforms" && parts[2] == "modules" -> {
                val platformId = parts[1].toInt()
                if (platformId !in 1..PLATFORMS) return 404 to """{"error":"Plataforma não encontrada"}"""
                val modules = (1..MODULES_PER_PLATFORM).joinToString(",") { i ->
                    """{"id":${(platformId - 1) * MODULES_PER_PLATFORM + i},"name":"Módulo ${"%02d".format(i)}"}"""
                }
                200 to "[$modules]"
            }
            parts.size == 3 && parts[0] == "modules" && parts[2] == "photos" -> {
                val moduleId = parts[1].toInt()
                val params = query.orEmpty().split('&').filter { it.isNotEmpty() }.associate { it.substringBefore('=') to it.substringAfter('=').toInt() }
                val offset = params["offset"] ?: 0
                val limit = params["limit"] ?: 50
                val end = minOf(offset + limit, PHOTOS_PER_MODULE)
                val items = (offset until end).joinToString(",") { i ->
                    """{"id":${(moduleId - 1) * PHOTOS_PER_MODULE + i + 1},"moduleId":$moduleId,"name":"Foto ${"%04d".format(i + 1)}","url":"https://example.com/m$moduleId/p${i + 1}"}"""
                }
                200 to """{"items":[$items],"offset":$offset,"limit":$limit,"total":$PHOTOS_PER_MODULE,"hasMore":${end < PHOTOS_PER_MODULE}}"""
            }
            else -> 404 to """{"error":"Não encontrado"}"""
        }
    }

    override fun close() = server.stop(0)

    companion object {
        const val PLATFORMS = 40
        const val MODULES_PER_PLATFORM = 40
        const val PHOTOS_PER_MODULE = 2000
    }
}
