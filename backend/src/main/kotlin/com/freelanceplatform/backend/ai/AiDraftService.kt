package com.freelanceplatform.backend.ai

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import tools.jackson.databind.ObjectMapper

@Service
class AiDraftService(private val model: OllamaClient, private val mapper: ObjectMapper) {
    fun questions(idea: String): QuestionsResponse {
        val schema = mapOf(
            "type" to "object", "properties" to mapOf("questions" to mapOf(
                "type" to "array", "items" to mapOf("type" to "string"), "minItems" to 1, "maxItems" to 5,
            )), "required" to listOf("questions"),
        )
        val result = model.generate(
            "Ты помощник заказчика фриланс-платформы. Задай от 3 до 5 коротких уточняющих вопросов на русском языке, " +
                "которые помогут составить техническое задание. Не придумывай сроки, бюджет и требования. Верни только JSON.",
            mapper.writeValueAsString(mapOf("idea" to idea.trim())), schema,
        )
        val questions = result.path("questions")
        if (!questions.isArray || questions.size() !in 1..5) invalidResponse()
        val items = (0 until questions.size()).map { index ->
            val item = questions.get(index)
            if (!item.isString) invalidResponse()
            item.asString().trim().also { value -> if (value.isEmpty() || value.length > 500) invalidResponse() }
        }
        return QuestionsResponse(items)
    }

    fun draft(request: DraftRequest): DraftResponse {
        val schema = mapOf(
            "type" to "object", "properties" to mapOf("draft" to mapOf("type" to "string")),
            "required" to listOf("draft"),
        )
        val result = model.generate(
            "Ты помощник заказчика фриланс-платформы. Составь на русском редактируемый черновик технического задания " +
                "по идее и ответам заказчика. Опиши цель, функции и ожидаемый результат. Не придумывай бюджет, сроки, " +
                "технологии и другие неуказанные требования: пометь неизвестное как требующее уточнения. " +
                "Не публикуй задачу и не обращайся к внешним источникам. Верни только JSON с полем draft.",
            mapper.writeValueAsString(mapOf("idea" to request.idea.trim(), "answers" to request.answers.map {
                mapOf("question" to it.question.trim(), "answer" to it.answer.trim())
            })), schema,
        )
        val value = result.path("draft")
        if (!value.isString) invalidResponse()
        val draft = value.asString().trim()
        if (draft.isEmpty() || draft.length > 20_000) invalidResponse()
        return DraftResponse(draft)
    }

    private fun invalidResponse(): Nothing =
        throw ResponseStatusException(HttpStatus.BAD_GATEWAY, "Не удалось получить подходящий ответ ИИ. Попробуйте ещё раз.")
}
