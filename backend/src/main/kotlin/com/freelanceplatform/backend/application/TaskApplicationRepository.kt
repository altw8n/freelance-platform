package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.profile.FreelancerProfileResponse
import com.freelanceplatform.backend.task.PricingType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import kotlin.jvm.optionals.getOrNull

@Repository
class TaskApplicationRepository(
    private val jdbc: JdbcClient,
) {
    fun insert(
        taskId: Long,
        freelancerId: Long,
        request: CreateTaskApplicationRequest,
    ): Boolean =
        jdbc.sql(
            """
            INSERT INTO task_applications
                (task_id, freelancer_id, price, duration_days, terms, pricing_type)
            VALUES
                (:taskId, :freelancerId, :price, :durationDays, :terms, :pricingType)
            ON CONFLICT (task_id, freelancer_id) DO NOTHING
            """.trimIndent(),
        )
            .param("taskId", taskId)
            .param("freelancerId", freelancerId)
            .param("price", request.price.intValueExact())
            .param("durationDays", request.durationDays.intValueExact())
            .param("terms", request.terms.trim())
            .param("pricingType", request.pricingType.name)
            .update() == 1

    fun findApplicationId(taskId: Long, freelancerId: Long): Long? =
        jdbc.sql(
            """
            SELECT id FROM task_applications
            WHERE task_id = :taskId AND freelancer_id = :freelancerId
            """.trimIndent(),
        )
            .param("taskId", taskId)
            .param("freelancerId", freelancerId)
            .query(Long::class.javaObjectType)
            .optional()
            .getOrNull()

    fun belongsToTask(taskId: Long, applicationId: Long): Boolean =
        jdbc.sql(
            "SELECT EXISTS (SELECT 1 FROM task_applications WHERE task_id = :taskId AND id = :applicationId)",
        )
            .param("taskId", taskId)
            .param("applicationId", applicationId)
            .query(Boolean::class.javaObjectType)
            .single()

    fun hasApplications(taskId: Long): Boolean =
        jdbc.sql("SELECT EXISTS (SELECT 1 FROM task_applications WHERE task_id = :taskId)")
            .param("taskId", taskId)
            .query(Boolean::class.javaObjectType)
            .single()

    fun countsForTasks(taskIds: List<Long>): Map<Long, Long> {
        if (taskIds.isEmpty()) return emptyMap()
        return jdbc.sql("SELECT task_id, COUNT(*) AS application_count FROM task_applications WHERE task_id IN (:ids) GROUP BY task_id")
            .param("ids", taskIds)
            .query { row, _ -> row.getLong("task_id") to row.getLong("application_count") }
            .list().toMap()
    }

    fun findByTaskId(taskId: Long): List<TaskApplicationResponse> =
        jdbc.sql(
            """
            SELECT a.id, a.freelancer_id, a.price, a.duration_days, a.terms, a.pricing_type,
                   p.first_name, p.last_name, p.middle_name,
                   p.university, p.github_url, p.about, p.specialization,
                   ARRAY(SELECT s.skill FROM freelancer_skills s WHERE s.user_id = p.user_id ORDER BY s.position) AS skills
            FROM task_applications a
            JOIN freelancer_profiles p ON p.user_id = a.freelancer_id
            WHERE a.task_id = :taskId
            ORDER BY a.id DESC
            """.trimIndent(),
        )
            .param("taskId", taskId)
            .query { row, _ ->
                TaskApplicationResponse(
                    id = row.getLong("id"),
                    freelancerId = row.getLong("freelancer_id"),
                    price = row.getInt("price"),
                    pricingType = PricingType.valueOf(checkNotNull(row.getString("pricing_type"))),
                    durationDays = row.getInt("duration_days"),
                    terms = row.getString("terms"),
                    profile = FreelancerProfileResponse(
                        firstName = row.getString("first_name"),
                        lastName = row.getString("last_name"),
                        middleName = row.getString("middle_name"),
                        university = row.getString("university"),
                        githubUrl = row.getString("github_url"),
                        about = row.getString("about"),
                        specialization = row.getString("specialization"),
                        skills = (row.getArray("skills").array as Array<*>).filterIsInstance<String>(),
                    ),
                )
            }
            .list()
}
