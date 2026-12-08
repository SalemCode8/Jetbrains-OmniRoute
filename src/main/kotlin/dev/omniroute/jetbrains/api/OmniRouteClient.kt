package dev.omniroute.jetbrains.api

import dev.omniroute.jetbrains.settings.OmniRouteConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ExecutionException

interface OmniRouteApi {
    suspend fun listModels(): List<String>
    suspend fun streamChat(request: ChatCompletionRequest, onEvent: suspend (ChatStreamEvent) -> Unit)
}

class OmniRouteClient(
    private val config: OmniRouteConfig,
    private val apiKey: String?,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    },
) : OmniRouteApi {
    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    override suspend fun listModels(): List<String> {
        val request = baseRequest(config.baseUrl, "models")
            .timeout(Duration.ofSeconds(config.requestTimeoutSeconds.toLong()))
            .GET()
            .build()

        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            throw OmniRouteException("OmniRoute model list failed: HTTP ${response.statusCode()} ${response.body().orEmpty().limit(500)}")
        }
        val parsed = try {
            json.decodeFromString<ModelsResponse>(response.body())
        } catch (error: Exception) {
            throw OmniRouteException("OmniRoute model list response was not valid JSON: ${error.message}", error)
        }
        return parsed.data.map { it.id }.filter { it.isNotBlank() }.distinct()
    }

    override suspend fun streamChat(request: ChatCompletionRequest, onEvent: suspend (ChatStreamEvent) -> Unit) {
        val body = json.encodeToString(request)
        val httpRequest = baseRequest(config.baseUrl, "chat/completions")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()

        val future = httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofInputStream())
        val coroutineJob = currentCoroutineContext().job
        coroutineJob.invokeOnCompletion { future.cancel(true) }

        val response = try {
            future.get()
        } catch (error: ExecutionException) {
            throw OmniRouteException("OmniRoute chat request failed: ${error.cause?.message ?: error.message}", error.cause ?: error)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException("OmniRoute chat request interrupted")
        }

        if (response.statusCode() !in 200..299) {
            val errorBody = response.body().use { it.readBytes().toString(Charsets.UTF_8) }
            throw OmniRouteException("OmniRoute chat failed: HTTP ${response.statusCode()} ${errorBody.limit(1000)}")
        }

        val parser = ChatCompletionsStreamParser(json)
        response.body().bufferedReader(Charsets.UTF_8).use { reader ->
            coroutineJob.invokeOnCompletion { runCatching { response.body().close() } }
            while (currentCoroutineContext().isActive) {
                val line = try {
                    reader.readLine()
                } catch (error: IOException) {
                    if (!currentCoroutineContext().isActive) throw CancellationException("OmniRoute stream cancelled")
                    throw OmniRouteException("OmniRoute stream read failed: ${error.message}", error)
                } ?: break
                for (event in parser.parseLine(line)) {
                    onEvent(event)
                }
            }
        }
    }

    private fun baseRequest(baseUrl: String, path: String): HttpRequest.Builder {
        val normalizedBase = baseUrl.trim().removeSuffix("/")
        val uri = URI.create("$normalizedBase/${path.removePrefix("/")}")
        val builder = HttpRequest.newBuilder(uri)
            .header("User-Agent", "OmniRoute-JetBrains/0.1")
        if (!apiKey.isNullOrBlank()) builder.header("Authorization", "Bearer $apiKey")
        return builder
    }

    private fun String.limit(maxLength: Int): String = if (length <= maxLength) this else take(maxLength) + "…"
}
