package com.freelanceplatform.backend.ai

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Semaphore
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@Component
class OllamaClient(
    private val mapper: ObjectMapper,
    @param:Value("\${app.ai.ollama-url}") private val url: String,
    @param:Value("\${app.ai.model}") private val model: String,
) {
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    private val capacity = Semaphore(1)

    fun generate(instruction: String, input: String, schema: Map<String, Any>): JsonNode {
        if (!capacity.tryAcquire()) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Помощник занят. Попробуйте ещё раз через некоторое время.")
        }
        try {
            val body = mapper.writeValueAsString(mapOf(
                "model" to model,
                "stream" to false,
                "format" to schema,
                "options" to mapOf("temperature" to 0.3, "num_predict" to 900, "num_ctx" to 8192),
                "messages" to listOf(
                    mapOf("role" to "system", "content" to instruction),
                    mapOf("role" to "user", "content" to input),
                ),
            ))
            val request = HttpRequest.newBuilder(URI.create("${url.trimEnd('/')}/api/chat"))
                .timeout(Duration.ofSeconds(300))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() !in 200..299 || response.body().length > 100_000) unavailable()
            val message = mapper.readTree(response.body()).path("message").path("content")
            if (!message.isString || message.asString().length > 30_000) unavailable()
            return mapper.readTree(message.asString())
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Запрос к помощнику прерван.", error)
        } catch (error: ResponseStatusException) {
            throw error
        } catch (error: Exception) {
            throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ИИ-помощник сейчас недоступен. Вы можете заполнить задачу самостоятельно.", error)
        } finally {
            capacity.release()
        }
    }

    private fun unavailable(): Nothing =
        throw ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ИИ-помощник сейчас недоступен. Вы можете заполнить задачу самостоятельно.")
}
