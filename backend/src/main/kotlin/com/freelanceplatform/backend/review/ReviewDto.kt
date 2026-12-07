package com.freelanceplatform.backend.review

import java.math.BigDecimal
import java.time.Instant

data class CreateReviewRequest(val rating: BigDecimal, val comment: String)
data class PublicReview(val id: Long, val rating: Int, val comment: String, val createdAt: Instant)
data class OrderReview(val review: PublicReview, val visible: Boolean)
data class ProfileReviews(val average: BigDecimal?, val count: Long, val items: List<PublicReview>, val nextBefore: Long?)
