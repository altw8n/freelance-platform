package com.freelanceplatform.backend.ai

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

class QuestionsRequest(
    @field:NotBlank @field:Size(max = 4000) val idea: String,
)
class DraftAnswer(
    @field:NotBlank @field:Size(max = 500) val question: String,
    @field:Size(max = 1500) val answer: String,
)
class DraftRequest(
    @field:NotBlank @field:Size(max = 4000) val idea: String,
    @field:Size(min = 1, max = 5) @field:Valid val answers: List<@Valid DraftAnswer>,
)
data class QuestionsResponse(val questions: List<String>)
data class DraftResponse(val draft: String)

@RestController
@RequestMapping("/api/ai")
class AiDraftController(private val service: AiDraftService) {
    @PostMapping("/task-questions")
    fun questions(@Valid @RequestBody request: QuestionsRequest): QuestionsResponse = service.questions(request.idea)

    @PostMapping("/task-draft")
    fun draft(@Valid @RequestBody request: DraftRequest): DraftResponse = service.draft(request)
}
