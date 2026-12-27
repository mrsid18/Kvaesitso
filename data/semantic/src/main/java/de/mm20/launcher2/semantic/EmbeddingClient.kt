package de.mm20.launcher2.semantic

import de.mm20.launcher2.preferences.search.SemanticSearchConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/** Goes up when the prompts change, so that everything indexed with the old ones is made again. */
private const val PROMPT_FORMAT = 1

/** What an index was made with. Vectors can only be compared if this is the same. */
internal fun madeWith(model: String) = "$PROMPT_FORMAT $model"

/** Names can come with an owner and a variant, such as "mlx-community/embeddinggemma-2-8bit". */
private fun String.isA(family: String) = contains(family, ignoreCase = true)

internal fun queryPrompt(model: String, query: String): String = when {
    model.isA("embeddinggemma") -> "task: search result | query: $query"
    model.isA("qwen3-embedding") ->
        "Instruct: Given a phone search query, retrieve the app, file or note the user wants\nQuery: $query"

    else -> query
}

internal fun documentPrompt(model: String, title: String, text: String): String = when {
    model.isA("embeddinggemma") -> "title: $title | text: $text"
    else -> "$title: $text"
}

/**
 * Matches scoring less are dropped. Low on purpose: nonsense can score higher than a right answer, so this
 * only removes what is certainly unrelated.
 */
internal fun minimumScore(model: String): Float = when {
    model.isA("embeddinggemma") -> 0.5f
    model.isA("qwen3-embedding") -> 0.45f
    else -> Float.NEGATIVE_INFINITY
}

internal class EmbeddingException(val error: SemanticError) : Exception(error.name)

@Serializable
private data class EmbeddingRequest(val model: String, val input: List<String>)

@Serializable
private data class EmbeddingResponse(val data: List<Embedding>)

@Serializable
private data class Embedding(val embedding: FloatArray, val index: Int)

private val json = Json { ignoreUnknownKeys = true }

/** The [count] vectors in an answer with [status] and [body], in the order of the inputs. */
internal fun parseEmbeddings(status: Int, body: String, model: String, count: Int): List<FloatArray> {
    if (status == 401 || status == 403) throw EmbeddingException(SemanticError.Unauthorized)
    if (status !in 200..299) {
        val missing = status == 404 || body.contains(model, ignoreCase = true)
        throw EmbeddingException(if (missing) SemanticError.ModelNotFound else SemanticError.BadResponse)
    }
    val data = try {
        json.decodeFromString<EmbeddingResponse>(body).data.sortedBy { it.index }
    } catch (e: IllegalArgumentException) {
        throw EmbeddingException(SemanticError.BadResponse)
    }
    val dimensions = data.firstOrNull()?.embedding?.size ?: 0
    val valid = data.size == count && dimensions > 0 && data.indices.all { i ->
        val (embedding, index) = data[i]
        index == i && embedding.size == dimensions && embedding.all { it.isFinite() }
    }
    if (!valid) throw EmbeddingException(SemanticError.BadResponse)
    return data.map { it.embedding }
}

/** Speaks the embeddings API of OpenAI, as Ollama and others do. */
internal class EmbeddingClient {
    private val http by lazy {
        HttpClient(OkHttp) {
            // So that the key and the text only go where the user said
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = 5_000
                // A batch on a slow computer that still has to load the model
                requestTimeoutMillis = 120_000
                socketTimeoutMillis = 120_000
            }
        }
    }

    /** One vector per text in [input]. Throws [EmbeddingException]. */
    suspend fun embed(config: SemanticSearchConfig, input: List<String>): List<FloatArray> {
        val url = config.url
        // Without a scheme, ktor would ask the phone itself
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            throw EmbeddingException(SemanticError.Unreachable)
        }
        try {
            val response = http.post(url.trimEnd('/') + "/embeddings") {
                if (config.apiKey.isNotBlank()) bearerAuth(config.apiKey)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(EmbeddingRequest(config.model, input)))
            }
            return parseEmbeddings(response.status.value, response.bodyAsText(), config.model, input.size)
        } catch (e: Exception) {
            // Cancelled from outside stays cancelled, in whatever form that arrives
            currentCoroutineContext().ensureActive()
            throw when (e) {
                is EmbeddingException -> e
                // A cancellation that isn't from outside is one of the time limits above
                is IOException, is CancellationException -> EmbeddingException(SemanticError.Unreachable)
                else -> EmbeddingException(SemanticError.BadResponse)
            }
        }
    }
}
