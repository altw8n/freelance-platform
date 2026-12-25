package com.freelanceplatform.backend.ai

import com.freelanceplatform.backend.PostgresTestConfiguration
import com.freelanceplatform.backend.account.AccountPrincipal
import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper
import kotlin.test.assertEquals

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration::class)
@Transactional
class AiApiIntegrationTest @Autowired constructor(
    private val mvc: MockMvc,
    private val users: UserRepository,
    private val mapper: ObjectMapper,
) {
    @Test
    fun `customer can get questions and generate a draft`() {
        calls.set(0)
        val user = users.saveAndFlush(User("test-${UUID.randomUUID()}@example.test", "hash", UserRole.CUSTOMER))
        val principal = AccountPrincipal(user, false)
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.authorities)
        val session = MockHttpSession().apply {
            setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context)
        }
        val csrf = mapper.readTree(mvc.perform(get("/api/accounts/csrf").session(session)).andReturn().response.contentAsString)
        fun send(path: String, body: String): String = mvc.perform(
            post(path).session(session).header(csrf.path("headerName").asString(), csrf.path("token").asString())
                .contentType(MediaType.APPLICATION_JSON).content(body),
        ).andExpect(status().isOk).andReturn().response.contentAsString

        val questions = mapper.readTree(send("/api/ai/task-questions", """{"idea":"Сайт для записи"}"""))
        assertEquals("Какие услуги нужны?", questions.path("questions").get(0).asString())
        val draft = mapper.readTree(send("/api/ai/task-draft", """{"idea":"Сайт для записи","answers":[{"question":"Какие услуги нужны?","answer":"Запись на консультацию"}]}"""))
        assertEquals("Сайт для записи на консультацию.", draft.path("draft").asString())
        assertEquals(2, calls.get())
    }

    companion object {
        private val calls = AtomicInteger()
        private val mapper = tools.jackson.databind.json.JsonMapper.builder().build()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/chat") { exchange ->
                exchange.requestBody.readBytes()
                val content = if (calls.getAndIncrement() == 0) """{"questions":["Какие услуги нужны?"]}"""
                    else """{"draft":"Сайт для записи на консультацию."}"""
                val bytes = mapper.writeValueAsBytes(mapOf("message" to mapOf("content" to content)))
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }
        @JvmStatic @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("app.ai.ollama-url") { "http://127.0.0.1:${server.address.port}" }
        }
        @JvmStatic @AfterAll
        fun stop() { server.stop(0) }
    }
}
