package com.freelanceplatform.backend.ai

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import tools.jackson.databind.json.JsonMapper
import kotlin.test.assertTrue

/** Opt-in smoke test; the ordinary CI suite does not download or run a model. */
@EnabledIfEnvironmentVariable(named = "AI_LIVE_TEST", matches = "true")
class AiModelLiveIntegrationTest {
    @Test
    fun `local model produces questions and a draft`() {
        val mapper = JsonMapper.builder().build()
        val url = checkNotNull(System.getenv("AI_LIVE_URL"))
        val service = AiDraftService(OllamaClient(mapper, url, "qwen3:4b-instruct"), mapper)
        val idea = "Нужен сайт для записи клиентов в небольшую студию."
        val questions = service.questions(idea).questions
        assertTrue(questions.isNotEmpty())
        println("Вопросы модели: $questions")
        val answers = questions.map { DraftAnswer(it, "Нужно уточнить.") }
        val draft = service.draft(DraftRequest(idea, answers)).draft
        assertTrue(draft.isNotBlank())
        println("Начало черновика: ${draft.take(300)}")
    }
}
