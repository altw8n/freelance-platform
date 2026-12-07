package com.freelanceplatform.backend.review

import com.freelanceplatform.backend.account.UserRepository
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api")
class ReviewController(private val reviews: ReviewService, private val users: UserRepository) {
    @PostMapping("/tasks/{taskId}/review")
    fun create(@PathVariable taskId: Long, @RequestBody request: CreateReviewRequest, principal: Principal): OrderReview =
        reviews.create(taskId, users.findByEmail(principal.name)?.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED), request)

    @GetMapping("/freelancer-profiles/{id}/reviews")
    fun profile(
        @PathVariable id: Long,
        @RequestParam(required = false) before: Long?,
        @RequestParam(defaultValue = "20") limit: Int,
    ): ProfileReviews = reviews.profile(id, before, limit)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body
}
