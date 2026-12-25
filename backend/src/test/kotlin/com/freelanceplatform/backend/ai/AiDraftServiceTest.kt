package com.freelanceplatform.backend.ai

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.json.JsonMapper
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AiDraftServiceTest {
    private val mapper = JsonMapper.builder().build()

    @Test
    fun `requests questions and returns an editable draft`() {
        val requests = mutableListOf<String>()
        val replies = ArrayDeque(listOf(
            """{"questions":["Какие услуги нужны?","Кто будет пользоваться сайтом?"]}""",
            """{"draft":"Цель: сайт для записи. Срок и бюджет нужно уточнить."}""",
        ))
        withServer({ body ->
            requests.add(body)
            200 to mapper.writeValueAsString(mapOf("message" to mapOf("content" to replies.removeFirst())))
        }) { service ->
            val questions = service.questions("Нужен сайт для записи")
            assertEquals(2, questions.questions.size)
            val draft = service.draft(DraftRequest("Нужен сайт для записи", questions.questions.map { DraftAnswer(it, "") }))
            assertTrue(draft.draft.contains("Срок и бюджет"))
            val payload = mapper.readTree(requests.first())
            assertEquals("qwen-test", payload.path("model").asString())
            assertTrue(payload.path("format").isObject)
        }
    }

    @Test
    fun `rejects invalid model output and reports an unavailable model`() {
        withServer({ 200 to mapper.writeValueAsString(mapOf("message" to mapOf("content" to """{"questions":[]}"""))) }) { service ->
            assertEquals(HttpStatus.BAD_GATEWAY, assertFailsWith<ResponseStatusException> { service.questions("Идея") }.statusCode)
        }
        withServer({ 404 to "{}" }) { service ->
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertFailsWith<ResponseStatusException> { service.questions("Идея") }.statusCode)
        }
    }

    private fun withServer(reply: (String) -> Pair<Int, String>, test: (AiDraftService) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/chat") { exchange ->
            val body = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            val (status, content) = reply(body)
            val bytes = content.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            test(AiDraftService(OllamaClient(mapper, "http://127.0.0.1:${server.address.port}", "qwen-test"), mapper))
        } finally {
            server.stop(0)
        }
    }
}
