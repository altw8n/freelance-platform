package com.freelanceplatform.backend.review

import com.freelanceplatform.backend.account.AccountPrincipal
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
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
class ReviewController(private val reviews: ReviewService) {
    @PostMapping("/tasks/{taskId}/review")
    fun create(@PathVariable taskId: Long, @RequestBody request: CreateReviewRequest, @AuthenticationPrincipal principal: AccountPrincipal): OrderReview =
        reviews.create(taskId, principal.userId, request)

    @GetMapping("/freelancer-profiles/{id}/reviews")
    fun profile(
        @PathVariable id: Long,
        @RequestParam(required = false) before: Long?,
        @RequestParam(defaultValue = "20") limit: Int,
    ): ProfileReviews = reviews.profile(id, before, limit)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body
}
