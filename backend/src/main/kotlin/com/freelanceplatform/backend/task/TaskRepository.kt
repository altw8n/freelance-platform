package com.freelanceplatform.backend.task

import jakarta.persistence.LockModeType
import java.time.Instant
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query

interface TaskRepository : JpaRepository<Task, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByIdAndCustomerId(id: Long, customerId: Long): Task?

    @Query(
        value = """
            SELECT t.* FROM tasks t
            WHERE t.status = 'OPEN'
                AND (:q = '' OR strpos(
                    lower((coalesce(t.title, '') || ' ' || coalesce(t.description, '')) COLLATE "pg_c_utf8"),
                    lower(CAST(:q AS text) COLLATE "pg_c_utf8")
                ) > 0)
                AND (:category = '' OR t.category = :category)
                AND (:pricingType = '' OR t.pricing_type = :pricingType)
                AND (:budget = '' OR (:budget = 'KNOWN') = (t.budget_type IN ('FIXED', 'HOURLY_RANGE')))
                AND (:afterId = 0 OR (COALESCE(t.published_at, TIMESTAMPTZ '1970-01-01 00:00:00+00'), t.id)
                    < (:afterDate, :afterId))
            ORDER BY COALESCE(t.published_at, TIMESTAMPTZ '1970-01-01 00:00:00+00') DESC, t.id DESC
            LIMIT :pageLimit
        """,
        nativeQuery = true,
    )
    fun findFeedPage(
        q: String,
        category: String,
        pricingType: String,
        budget: String,
        afterDate: Instant,
        afterId: Long,
        pageLimit: Int,
    ): List<Task>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedById(id: Long): Task?

    fun findAllByCustomerIdOrderByIdDesc(customerId: Long): List<Task>
}
