package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.profile.FreelancerProfileResponse
import com.freelanceplatform.backend.task.PricingType
import com.freelanceplatform.backend.task.TaskStatus
import java.sql.ResultSet
import java.time.OffsetDateTime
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
            .param("durationDays", request.durationDays?.intValueExact(), java.sql.Types.INTEGER)
            .param("terms", request.terms.trim())
            .param("pricingType", request.pricingType.name)
            .update() == 1

    internal fun findByFreelancer(taskId: Long, freelancerId: Long): ApplicationIdentity? =
        jdbc.sql(
            """
            SELECT id, closure_reason FROM task_applications
            WHERE task_id = :taskId AND freelancer_id = :freelancerId
            """.trimIndent(),
        )
            .param("taskId", taskId)
            .param("freelancerId", freelancerId)
            .query { row, _ -> row.applicationIdentity() }
            .optional()
            .getOrNull()

    internal fun findById(taskId: Long, applicationId: Long): ApplicationIdentity? =
        jdbc.sql(
            "SELECT id, closure_reason FROM task_applications WHERE task_id = :taskId AND id = :applicationId",
        )
            .param("taskId", taskId)
            .param("applicationId", applicationId)
            .query { row, _ -> row.applicationIdentity() }
            .optional()
            .getOrNull()

    internal fun close(applicationId: Long, reason: ApplicationClosureReason) {
        jdbc.sql("UPDATE task_applications SET closure_reason = :reason WHERE id = :id AND closure_reason IS NULL")
            .param("id", applicationId)
            .param("reason", reason.name)
            .update()
    }

    fun findMine(freelancerId: Long, selectedOnly: Boolean): List<MyTaskApplicationResponse> =
        jdbc.sql(
            """
            SELECT a.*, t.title AS task_title, t.status AS task_status, t.selected_application_id, c.id AS conversation_id
            FROM task_applications a
            JOIN tasks t ON t.id = a.task_id
            LEFT JOIN conversations c ON c.application_id = a.id
            WHERE a.freelancer_id = :freelancerId AND (NOT :selectedOnly OR t.selected_application_id = a.id)
            ORDER BY a.created_at DESC NULLS LAST, a.id DESC
            """.trimIndent(),
        )
            .param("freelancerId", freelancerId)
            .param("selectedOnly", selectedOnly)
            .query { row, _ ->
                val identity = row.applicationIdentity()
                val status = TaskStatus.valueOf(row.getString("task_status"))
                val state = identity.state(status, row.getObject("selected_application_id", Long::class.javaObjectType))
                MyTaskApplicationResponse(
                    id = identity.id,
                    taskId = row.getLong("task_id"),
                    taskTitle = row.getString("task_title"),
                    taskStatus = status,
                    price = row.getInt("price"),
                    pricingType = PricingType.valueOf(row.getString("pricing_type")),
                    durationDays = row.getObject("duration_days", Int::class.javaObjectType),
                    terms = row.getString("terms"),
                    createdAt = row.getObject("created_at", OffsetDateTime::class.java)?.toInstant(),
                    state = state,
                    canWithdraw = canWithdrawApplication(state, status),
                    conversationId = row.getObject("conversation_id", Long::class.javaObjectType),
                )
            }
            .list()

    fun hasApplications(taskId: Long): Boolean =
        jdbc.sql("SELECT EXISTS (SELECT 1 FROM task_applications WHERE task_id = :taskId)")
            .param("taskId", taskId)
            .query(Boolean::class.javaObjectType)
            .single()

    fun countsForTasks(taskIds: List<Long>): Map<Long, Long> {
        if (taskIds.isEmpty()) return emptyMap()
        return jdbc.sql(
            "SELECT task_id, COUNT(*) AS application_count FROM task_applications " +
                "WHERE task_id IN (:ids) AND closure_reason IS NULL GROUP BY task_id",
        )
            .param("ids", taskIds)
            .query { row, _ -> row.getLong("task_id") to row.getLong("application_count") }
            .list().toMap()
    }

    fun findByTaskId(taskId: Long, taskStatus: TaskStatus, selectedId: Long?): List<TaskApplicationResponse> =
        jdbc.sql(
            """
            SELECT a.id, a.freelancer_id, a.price, a.duration_days, a.terms, a.pricing_type, a.created_at, a.closure_reason,
                   p.first_name, p.last_name, p.middle_name,
                   p.university, p.github_url, p.about, p.specialization, c.id AS conversation_id,
                   ARRAY(SELECT s.skill FROM freelancer_skills s WHERE s.user_id = p.user_id ORDER BY s.position) AS skills
            FROM task_applications a
            JOIN freelancer_profiles p ON p.user_id = a.freelancer_id
            LEFT JOIN conversations c ON c.application_id = a.id
            WHERE a.task_id = :taskId
            ORDER BY a.created_at DESC NULLS LAST, a.id DESC
            """.trimIndent(),
        )
            .param("taskId", taskId)
            .query { row, _ ->
                TaskApplicationResponse(
                    id = row.getLong("id"),
                    freelancerId = row.getLong("freelancer_id"),
                    price = row.getInt("price"),
                    pricingType = PricingType.valueOf(checkNotNull(row.getString("pricing_type"))),
                    durationDays = row.getObject("duration_days", Int::class.javaObjectType),
                    terms = row.getString("terms"),
                    createdAt = row.getObject("created_at", OffsetDateTime::class.java)?.toInstant(),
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
                    selected = row.getLong("id") == selectedId,
                    state = row.applicationIdentity().state(taskStatus, selectedId),
                    conversationId = row.getObject("conversation_id", Long::class.javaObjectType),
                )
            }
            .list()

    private fun ResultSet.applicationIdentity() = ApplicationIdentity(
        getLong("id"),
        getString("closure_reason")?.let(ApplicationClosureReason::valueOf),
    )
}
