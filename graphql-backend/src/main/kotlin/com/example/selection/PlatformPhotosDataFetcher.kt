package com.example.selection

import com.netflix.graphql.dgs.DgsComponent
import com.netflix.graphql.dgs.DgsQuery
import com.netflix.graphql.dgs.InputArgument
import com.netflix.graphql.dgs.exceptions.DgsBadRequestException
import com.netflix.graphql.dgs.exceptions.DgsEntityNotFoundException
import com.netflix.graphql.dgs.exceptions.DgsException
import com.netflix.graphql.types.errors.ErrorType
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClientException

/** A API REST está fora do ar ou respondeu com erro inesperado. */
class RestApiUnavailableException(cause: Exception) :
    DgsException("Serviço de fotos indisponível. Tente novamente mais tarde.", cause, ErrorType.UNAVAILABLE)

/** Resposta de `platformPhotos`, com os nomes do schema GraphQL. */
data class PlatformPhotoPage(
    val items: List<Photo>,
    val total: Int,
    val offset: Int,
    val limit: Int,
    val hasNextPage: Boolean,
)

@DgsComponent
class PlatformPhotosDataFetcher(private val restApi: RestApiClient) {

    @DgsQuery
    fun platformPhotos(
        @InputArgument platformId: String,
        @InputArgument offset: Int,
        @InputArgument limit: Int,
    ): PlatformPhotoPage {
        val platformNumber = platformId.toLongOrNull()
            ?: throw DgsBadRequestException("platformId deve ser um número, mas foi \"$platformId\"")
        
        if (offset < 0) throw DgsBadRequestException("offset deve ser um inteiro >= 0, mas foi $offset")
        
        if (limit !in 1..MAX_LIMIT) throw DgsBadRequestException("limit deve estar entre 1 e $MAX_LIMIT, mas foi $limit")

        val modules = callRestApi {
            try {
                restApi.modules(platformNumber)
            } catch (e: HttpClientErrorException.NotFound) {
                throw DgsEntityNotFoundException("Plataforma $platformId não encontrada")
            }
        }
        val total = modules.size * PHOTOS_PER_MODULE

        // Posição global -> (módulo, posição dentro dele). Depois, completa a página
        // com os módulos seguintes até juntar `limit` fotos ou acabarem os módulos.
        // Como limit <= 200 < 2000, isso nunca passa de 2 chamadas de fotos.
        val items = mutableListOf<Photo>()
        var moduleIndex = offset / PHOTOS_PER_MODULE
        var positionInModule = offset % PHOTOS_PER_MODULE
        while (items.size < limit && moduleIndex < modules.size) {
            val page = callRestApi { restApi.photos(modules[moduleIndex].id, positionInModule, limit - items.size) }
            items += page.items
            moduleIndex++
            positionInModule = 0
        }

        return PlatformPhotoPage(items, total, offset, limit, hasNextPage = offset + items.size < total)
    }

    /** Converte qualquer falha da REST em um erro GraphQL claro, sem vazar detalhes internos. */
    private fun <T> callRestApi(call: () -> T): T =
        try {
            call()
        } catch (e: RestClientException) {
            throw RestApiUnavailableException(e)
        }

    private companion object {
        const val PHOTOS_PER_MODULE = 2000
        const val MAX_LIMIT = 200
    }
}
