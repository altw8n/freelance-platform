package com.freelanceplatform.backend.review

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import org.hibernate.annotations.Generated
import org.springframework.data.domain.PageRequest
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Entity
@Table(name = "order_reviews")
class ReviewEntity(
    @field:Column(name = "task_id", nullable = false) val taskId: Long,
    @field:Column(name = "attempt_id", nullable = false) val attemptId: Long,
    @field:Column(name = "author_id", nullable = false) val authorId: Long,
    @field:Column(name = "freelancer_id", nullable = false) val freelancerId: Long,
    @field:Column(nullable = false) val rating: Int,
    @field:Column(nullable = false) val comment: String,
) {
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set

    @field:Generated
    @field:Column(name = "created_at", insertable = false, updatable = false)
    var createdAt: Instant? = null
        protected set

    @field:Column(name = "hidden_at")
    var hiddenAt: Instant? = null
        protected set

    @field:Column(name = "hidden_by")
    var hiddenBy: Long? = null
        protected set

    fun publicReview(): PublicReview = PublicReview(checkNotNull(id), rating, comment, checkNotNull(createdAt))
    fun orderReview(): OrderReview = OrderReview(publicReview(), hiddenAt == null)
}

interface ReviewJpaRepository : JpaRepository<ReviewEntity, Long> {
    fun findByTaskId(taskId: Long): ReviewEntity?

    fun findByFreelancerIdAndHiddenAtIsNullAndIdLessThanOrderByIdDesc(
        freelancerId: Long, before: Long, page: org.springframework.data.domain.Pageable,
    ): List<ReviewEntity>

    @Query(value = "SELECT round(avg(rating), 2) FROM order_reviews WHERE freelancer_id = :id AND hidden_at IS NULL", nativeQuery = true)
    fun averageRating(id: Long): BigDecimal?

    fun countByFreelancerIdAndHiddenAtIsNull(freelancerId: Long): Long

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE order_reviews SET hidden_at = clock_timestamp(), hidden_by = :operatorId WHERE id = :id AND hidden_at IS NULL", nativeQuery = true)
    fun hideVisible(id: Long, operatorId: Long): Int
}

@Repository
class ReviewRepository(private val reviews: ReviewJpaRepository) {
    fun findForTask(taskId: Long): OrderReview? = reviews.findByTaskId(taskId)?.orderReview()

    fun find(id: Long): OrderReview? = reviews.findById(id).orElse(null)?.orderReview()

    fun insert(taskId: Long, attemptId: Long, authorId: Long, freelancerId: Long, rating: Int, comment: String): OrderReview =
        reviews.saveAndFlush(ReviewEntity(taskId, attemptId, authorId, freelancerId, rating, comment)).orderReview()

    fun profile(freelancerId: Long, before: Long, limit: Int): ProfileReviews {
        val average = reviews.averageRating(freelancerId)
        val count = reviews.countByFreelancerIdAndHiddenAtIsNull(freelancerId)
        val rows = reviews.findByFreelancerIdAndHiddenAtIsNullAndIdLessThanOrderByIdDesc(
            freelancerId, before, PageRequest.of(0, limit + 1),
        ).map { it.publicReview() }
        val page = rows.take(limit)
        return ProfileReviews(average, count, page, if (rows.size > limit) page.last().id else null)
    }

    fun hide(id: Long, operatorId: Long): Boolean = reviews.hideVisible(id, operatorId) == 1
}
