package com.freelanceplatform.backend.agreement

import com.freelanceplatform.backend.common.JpaNativeQueries
import com.freelanceplatform.backend.common.instantOrNull
import com.freelanceplatform.backend.common.int
import com.freelanceplatform.backend.common.intOrNull
import com.freelanceplatform.backend.common.long
import com.freelanceplatform.backend.common.longOrNull
import com.freelanceplatform.backend.common.string
import com.freelanceplatform.backend.task.PricingType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.Tuple
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Entity
@Table(name = "terms_versions")
class TermsVersionEntity(
    @field:Column(name = "attempt_id") val attemptId: Long,
    @field:Column(name = "version_number") val versionNumber: Int,
    @field:Column(name = "author_id") val authorId: Long,
    val scope: String?,
    val exclusions: String?,
    @field:Enumerated(EnumType.STRING) @field:Column(name = "pricing_type") val pricingType: PricingType,
    val price: Int,
    @field:Column(name = "estimated_hours") val estimatedHours: Int?,
    @field:Column(name = "hour_limit") val hourLimit: Int?,
    @field:Column(name = "duration_days") val durationDays: Int?,
    @field:Column(name = "acceptance_criteria") val acceptanceCriteria: String?,
    val materials: String?,
    @field:Column(name = "additional_expenses") val additionalExpenses: String?,
    @field:Column(name = "revision_policy") val revisionPolicy: String?,
) {
    @field:Id @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
}
interface TermsVersionJpaRepository : JpaRepository<TermsVersionEntity, Long>

@Repository
class AgreementRepository(private val sql: JpaNativeQueries, private val termsVersions: TermsVersionJpaRepository) {
    fun open(taskId: Long, applicationId: Long): Long = sql.rows(
        """
        WITH attempt AS (INSERT INTO agreement_attempts (task_id, application_id)
            VALUES (:taskId, :applicationId) RETURNING id, task_id, application_id)
        INSERT INTO terms_versions (attempt_id, version_number, author_id, scope, pricing_type, price, duration_days)
        SELECT ag.id, 1, t.customer_id, t.description, a.pricing_type, a.price, COALESCE(a.duration_days, t.estimated_days)
        FROM attempt ag JOIN tasks t ON t.id = ag.task_id JOIN task_applications a ON a.id = ag.application_id
        RETURNING attempt_id
        """.trimIndent(), mapOf("taskId" to taskId, "applicationId" to applicationId),
    ).single().long("attempt_id")

    private val participantQuery = """
        SELECT ag.*, t.customer_id, a.freelancer_id, concat_ws(' ', p.first_name, p.last_name) AS freelancer_name
        FROM agreement_attempts ag JOIN tasks t ON t.id = ag.task_id
        JOIN task_applications a ON a.id = ag.application_id JOIN freelancer_profiles p ON p.user_id = a.freelancer_id
        WHERE ag.task_id = :taskId AND (t.customer_id = :actorId OR a.freelancer_id = :actorId)
    """.trimIndent()

    fun list(taskId: Long, actorId: Long): List<AgreementSummary> =
        sql.rows("$participantQuery ORDER BY ag.id DESC", mapOf("taskId" to taskId, "actorId" to actorId)).map { it.summary() }

    internal fun find(taskId: Long, attemptId: Long, actorId: Long): AgreementAttempt? =
        sql.rows("$participantQuery AND ag.id = :attemptId", mapOf("taskId" to taskId, "attemptId" to attemptId, "actorId" to actorId)).singleOrNull()?.attempt()

    internal fun findCurrent(taskId: Long, actorId: Long): AgreementAttempt? =
        sql.rows("$participantQuery AND ag.archived_at IS NULL AND ag.application_id = t.selected_application_id", mapOf("taskId" to taskId, "actorId" to actorId)).singleOrNull()?.attempt()

    fun versionNumber(id: Long): Int = termsVersions.findById(id).orElseThrow().versionNumber

    fun isParticipant(taskId: Long, actorId: Long): Boolean = sql.scalar(
        """SELECT EXISTS (SELECT 1 FROM agreement_attempts ag JOIN task_applications a ON a.id = ag.application_id
           JOIN tasks t ON t.id = ag.task_id WHERE ag.task_id = :taskId AND (t.customer_id = :actorId OR a.freelancer_id = :actorId))""",
        mapOf("taskId" to taskId, "actorId" to actorId),
    ) as Boolean

    internal fun versions(attempt: AgreementAttempt, latestOnly: Boolean = false): List<TermsVersion> {
        val limit = if (latestOnly) "LIMIT 1" else ""
        return sql.rows(
            """SELECT v.*, customer.accepted_at AS customer_accepted_at, freelancer.accepted_at AS freelancer_accepted_at
               FROM terms_versions v
               LEFT JOIN terms_acceptances customer ON customer.version_id = v.id AND customer.participant_id = :customerId
               LEFT JOIN terms_acceptances freelancer ON freelancer.version_id = v.id AND freelancer.participant_id = :freelancerId
               WHERE v.attempt_id = :attemptId ORDER BY v.version_number DESC $limit""",
            mapOf("attemptId" to attempt.summary.id, "customerId" to attempt.customerId, "freelancerId" to attempt.freelancerId),
        ).map { it.version(attempt) }
    }

    internal fun propose(attemptId: Long, versionNumber: Int, actorId: Long, terms: TermsContent) {
        termsVersions.save(TermsVersionEntity(attemptId, versionNumber, actorId, terms.scope, terms.exclusions,
            terms.pricingType, terms.price, terms.estimatedHours, terms.hourLimit, terms.durationDays,
            terms.acceptanceCriteria, terms.materials, terms.additionalExpenses, terms.revisionPolicy))
    }

    internal fun accept(versionId: Long, actorId: Long): Boolean = sql.update(
        "INSERT INTO terms_acceptances (version_id, participant_id) VALUES (:versionId, :actorId) ON CONFLICT (version_id, participant_id) DO NOTHING",
        mapOf("versionId" to versionId, "actorId" to actorId),
    ) == 1
    internal fun revoke(versionId: Long, actorId: Long): Boolean = sql.update(
        "DELETE FROM terms_acceptances WHERE version_id = :versionId AND participant_id = :actorId", mapOf("versionId" to versionId, "actorId" to actorId),
    ) == 1
    internal fun applyAcceptedVersion(attemptId: Long, versionId: Long) {
        sql.update("UPDATE agreement_attempts SET accepted_version_id = :versionId, started_at = COALESCE(started_at, clock_timestamp()) WHERE id = :attemptId", mapOf("attemptId" to attemptId, "versionId" to versionId))
    }
    internal fun archive(attemptId: Long, actorId: Long, reason: String) {
        sql.update("UPDATE agreement_attempts SET archived_at = clock_timestamp(), archived_by = :actorId, archive_reason = :reason WHERE id = :attemptId", mapOf("attemptId" to attemptId, "actorId" to actorId, "reason" to reason))
    }
    private fun Tuple.summary() = AgreementSummary(long("id"), checkNotNull(string("freelancer_name")), checkNotNull(instantOrNull("created_at")), instantOrNull("archived_at"))
    private fun Tuple.attempt() = AgreementAttempt(summary(), long("application_id"), long("customer_id"), long("freelancer_id"), longOrNull("accepted_version_id"), instantOrNull("started_at"), longOrNull("archived_by"), string("archive_reason"))
    private fun Tuple.version(attempt: AgreementAttempt) = TermsVersion(
        long("id"), int("version_number"), attempt.roleOf(long("author_id")), checkNotNull(instantOrNull("created_at")),
        TermsContent(string("scope"), string("exclusions"), PricingType.valueOf(checkNotNull(string("pricing_type"))), int("price"),
            intOrNull("estimated_hours"), intOrNull("hour_limit"), intOrNull("duration_days"), string("acceptance_criteria"),
            string("materials"), string("additional_expenses"), string("revision_policy")),
        instantOrNull("customer_accepted_at"), instantOrNull("freelancer_accepted_at"),
    )
}
