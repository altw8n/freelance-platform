package com.freelanceplatform.backend.review

import java.sql.ResultSet
import java.time.OffsetDateTime
import kotlin.jvm.optionals.getOrNull
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class ReviewRepository(private val jdbc: JdbcClient) {
    fun findForTask(taskId: Long): OrderReview? =
        jdbc.sql("SELECT * FROM order_reviews WHERE task_id = :taskId")
            .param("taskId", taskId).query { row, _ -> row.orderReview() }.optional().getOrNull()

    fun find(id: Long): OrderReview? =
        jdbc.sql("SELECT * FROM order_reviews WHERE id = :id")
            .param("id", id).query { row, _ -> row.orderReview() }.optional().getOrNull()

    fun insert(taskId: Long, attemptId: Long, authorId: Long, freelancerId: Long, rating: Int, comment: String): OrderReview =
        jdbc.sql(
            """
            INSERT INTO order_reviews (task_id, attempt_id, author_id, freelancer_id, rating, comment)
            VALUES (:taskId, :attemptId, :authorId, :freelancerId, :rating, :comment) RETURNING *
            """.trimIndent(),
        ).param("taskId", taskId).param("attemptId", attemptId).param("authorId", authorId)
            .param("freelancerId", freelancerId).param("rating", rating).param("comment", comment)
            .query { row, _ -> row.orderReview() }.single()

    fun profile(freelancerId: Long, before: Long, limit: Int): ProfileReviews {
        val (average, count) = jdbc.sql(
            """
            SELECT round(avg(rating), 2) AS average, count(*) AS total
            FROM order_reviews WHERE freelancer_id = :id AND hidden_at IS NULL
            """.trimIndent(),
        ).param("id", freelancerId).query { row, _ -> row.getBigDecimal("average") to row.getLong("total") }.single()
        val rows = jdbc.sql(
            """
            SELECT * FROM order_reviews WHERE freelancer_id = :id AND hidden_at IS NULL AND id < :before
            ORDER BY id DESC LIMIT :limit
            """.trimIndent(),
        ).param("id", freelancerId).param("before", before).param("limit", limit + 1)
            .query { row, _ -> row.publicReview() }.list()
        val page = rows.take(limit)
        return ProfileReviews(average, count, page, if (rows.size > limit) page.last().id else null)
    }

    fun hide(id: Long, operatorId: Long): Boolean =
        jdbc.sql("UPDATE order_reviews SET hidden_at = clock_timestamp(), hidden_by = :operatorId WHERE id = :id AND hidden_at IS NULL")
            .param("id", id).param("operatorId", operatorId).update() == 1

    private fun ResultSet.orderReview() = OrderReview(publicReview(), getObject("hidden_at") == null)

    private fun ResultSet.publicReview() = PublicReview(
        getLong("id"), getInt("rating"), getString("comment"), getObject("created_at", OffsetDateTime::class.java).toInstant(),
    )
}
