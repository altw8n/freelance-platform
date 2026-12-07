package com.freelanceplatform.backend.agreement

import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.task.PricingType
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.jvm.optionals.getOrNull
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class AgreementRepository(private val jdbc: JdbcClient) {
    fun open(taskId: Long, applicationId: Long): Long =
        jdbc.sql(
            """
            WITH attempt AS (
                INSERT INTO agreement_attempts (task_id, application_id)
                VALUES (:taskId, :applicationId) RETURNING id, task_id, application_id
            )
            INSERT INTO terms_versions (attempt_id, version_number, author_id, scope, pricing_type, price, duration_days)
            SELECT ag.id, 1, t.customer_id, t.description, a.pricing_type, a.price, COALESCE(a.duration_days, t.estimated_days)
            FROM attempt ag
            JOIN tasks t ON t.id = ag.task_id
            JOIN task_applications a ON a.id = ag.application_id
            RETURNING attempt_id
            """.trimIndent(),
        ).param("taskId", taskId).param("applicationId", applicationId).query(Long::class.javaObjectType).single()

    private val participantQuery = """
        SELECT ag.*, t.customer_id, a.freelancer_id, concat_ws(' ', p.first_name, p.last_name) AS freelancer_name
        FROM agreement_attempts ag
        JOIN tasks t ON t.id = ag.task_id
        JOIN task_applications a ON a.id = ag.application_id
        JOIN freelancer_profiles p ON p.user_id = a.freelancer_id
        WHERE ag.task_id = :taskId AND (t.customer_id = :actorId OR a.freelancer_id = :actorId)
    """.trimIndent()

    fun list(taskId: Long, actorId: Long): List<AgreementSummary> =
        jdbc.sql("$participantQuery ORDER BY ag.id DESC")
            .param("taskId", taskId).param("actorId", actorId)
            .query { row, _ -> row.summary() }.list()

    internal fun find(taskId: Long, attemptId: Long, actorId: Long): AgreementAttempt? =
        jdbc.sql("$participantQuery AND ag.id = :attemptId")
            .param("taskId", taskId).param("attemptId", attemptId).param("actorId", actorId)
            .query { row, _ -> row.attempt() }.optional().getOrNull()

    internal fun findCurrent(taskId: Long, actorId: Long): AgreementAttempt? =
        jdbc.sql("$participantQuery AND ag.archived_at IS NULL AND ag.application_id = t.selected_application_id")
            .param("taskId", taskId).param("actorId", actorId)
            .query { row, _ -> row.attempt() }.optional().getOrNull()

    fun versionNumber(id: Long): Int =
        jdbc.sql("SELECT version_number FROM terms_versions WHERE id = :id")
            .param("id", id).query(Int::class.javaObjectType).single()

    fun isParticipant(taskId: Long, actorId: Long): Boolean =
        jdbc.sql(
            """
            SELECT EXISTS (
                SELECT 1 FROM agreement_attempts ag
                JOIN task_applications a ON a.id = ag.application_id
                JOIN tasks t ON t.id = ag.task_id
                WHERE ag.task_id = :taskId AND (t.customer_id = :actorId OR a.freelancer_id = :actorId)
            )
            """.trimIndent(),
        ).param("taskId", taskId).param("actorId", actorId).query(Boolean::class.javaObjectType).single()

    internal fun versions(attempt: AgreementAttempt, latestOnly: Boolean = false): List<TermsVersion> {
        val limit = if (latestOnly) "LIMIT 1" else ""
        return jdbc.sql(
            """
            SELECT v.*, customer.accepted_at AS customer_accepted_at, freelancer.accepted_at AS freelancer_accepted_at
            FROM terms_versions v
            LEFT JOIN terms_acceptances customer ON customer.version_id = v.id AND customer.participant_id = :customerId
            LEFT JOIN terms_acceptances freelancer ON freelancer.version_id = v.id AND freelancer.participant_id = :freelancerId
            WHERE v.attempt_id = :attemptId ORDER BY v.version_number DESC $limit
            """.trimIndent(),
        ).param("attemptId", attempt.summary.id).param("customerId", attempt.customerId).param("freelancerId", attempt.freelancerId)
            .query { row, _ -> row.version(attempt) }.list()
    }

    internal fun propose(attemptId: Long, versionNumber: Int, actorId: Long, terms: TermsContent) {
        jdbc.sql(
            """
            INSERT INTO terms_versions (
                attempt_id, version_number, author_id, scope, exclusions, pricing_type, price, estimated_hours,
                hour_limit, duration_days, acceptance_criteria, materials, additional_expenses, revision_policy
            ) VALUES (
                :attemptId, :number, :actorId, :scope, :exclusions, :pricingType, :price, :estimatedHours,
                :hourLimit, :durationDays, :criteria, :materials, :expenses, :revisions
            )
            """.trimIndent(),
        ).param("attemptId", attemptId).param("number", versionNumber).param("actorId", actorId)
            .param("scope", terms.scope, Types.VARCHAR).param("exclusions", terms.exclusions, Types.VARCHAR)
            .param("pricingType", terms.pricingType.name).param("price", terms.price)
            .param("estimatedHours", terms.estimatedHours, Types.INTEGER).param("hourLimit", terms.hourLimit, Types.INTEGER)
            .param("durationDays", terms.durationDays, Types.INTEGER).param("criteria", terms.acceptanceCriteria, Types.VARCHAR)
            .param("materials", terms.materials, Types.VARCHAR).param("expenses", terms.additionalExpenses, Types.VARCHAR)
            .param("revisions", terms.revisionPolicy, Types.VARCHAR).update()
    }

    internal fun accept(versionId: Long, actorId: Long): Boolean =
        jdbc.sql(
            """
            INSERT INTO terms_acceptances (version_id, participant_id) VALUES (:versionId, :actorId)
            ON CONFLICT (version_id, participant_id) DO NOTHING
            """.trimIndent(),
        ).param("versionId", versionId).param("actorId", actorId).update() == 1

    internal fun revoke(versionId: Long, actorId: Long): Boolean =
        jdbc.sql("DELETE FROM terms_acceptances WHERE version_id = :versionId AND participant_id = :actorId")
            .param("versionId", versionId).param("actorId", actorId).update() == 1

    internal fun applyAcceptedVersion(attemptId: Long, versionId: Long) {
        jdbc.sql(
            """
            UPDATE agreement_attempts SET accepted_version_id = :versionId, started_at = COALESCE(started_at, clock_timestamp())
            WHERE id = :attemptId
            """.trimIndent(),
        ).param("attemptId", attemptId).param("versionId", versionId).update()
    }

    internal fun archive(attemptId: Long, actorId: Long, reason: String) {
        jdbc.sql(
            """
            UPDATE agreement_attempts SET archived_at = clock_timestamp(), archived_by = :actorId, archive_reason = :reason
            WHERE id = :attemptId
            """.trimIndent(),
        ).param("attemptId", attemptId).param("actorId", actorId).param("reason", reason).update()
    }

    private fun ResultSet.summary() = AgreementSummary(
        getLong("id"), getString("freelancer_name"), checkNotNull(instant("created_at")), instant("archived_at"),
    )

    private fun ResultSet.attempt() = AgreementAttempt(
        summary = summary(),
        applicationId = getLong("application_id"),
        customerId = getLong("customer_id"),
        freelancerId = getLong("freelancer_id"),
        acceptedVersionId = getObject("accepted_version_id", Long::class.javaObjectType),
        startedAt = instant("started_at"),
        archivedBy = getObject("archived_by", Long::class.javaObjectType),
        archiveReason = getString("archive_reason"),
    )

    private fun ResultSet.version(attempt: AgreementAttempt) = TermsVersion(
        id = getLong("id"),
        number = getInt("version_number"),
        author = attempt.roleOf(getLong("author_id")),
        createdAt = checkNotNull(instant("created_at")),
        terms = TermsContent(
            scope = getString("scope"),
            exclusions = getString("exclusions"),
            pricingType = PricingType.valueOf(getString("pricing_type")),
            price = getInt("price"),
            estimatedHours = integer("estimated_hours"),
            hourLimit = integer("hour_limit"),
            durationDays = integer("duration_days"),
            acceptanceCriteria = getString("acceptance_criteria"),
            materials = getString("materials"),
            additionalExpenses = getString("additional_expenses"),
            revisionPolicy = getString("revision_policy"),
        ),
        customerAcceptedAt = instant("customer_accepted_at"),
        freelancerAcceptedAt = instant("freelancer_accepted_at"),
    )

    private fun ResultSet.instant(name: String): Instant? = getObject(name, OffsetDateTime::class.java)?.toInstant()
    private fun ResultSet.integer(name: String): Int? = getObject(name, Int::class.javaObjectType)
}
