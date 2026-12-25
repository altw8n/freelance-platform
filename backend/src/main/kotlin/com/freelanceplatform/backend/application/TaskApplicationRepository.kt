package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.message.ConversationRepository
import com.freelanceplatform.backend.profile.FreelancerProfileRepository
import com.freelanceplatform.backend.profile.FreelancerProfileResponse
import com.freelanceplatform.backend.profile.ProfileSkillsRepository
import com.freelanceplatform.backend.task.PricingType
import com.freelanceplatform.backend.task.TaskRepository
import com.freelanceplatform.backend.task.TaskStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Entity
@Table(name = "task_applications")
class TaskApplicationEntity(
    @field:Column(name = "task_id", nullable = false) val taskId: Long,
    @field:Column(name = "freelancer_id", nullable = false) val freelancerId: Long,
    @field:Column(nullable = false) val price: Int,
    @field:Column(name = "duration_days") val durationDays: Int?,
    @field:Column(nullable = false) val terms: String,
    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "pricing_type", nullable = false) val pricingType: PricingType,
) {
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set

    @field:Column(name = "created_at", insertable = false, updatable = false)
    var createdAt: Instant? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "closure_reason")
    internal var closureReason: ApplicationClosureReason? = null

    internal fun identity() = ApplicationIdentity(checkNotNull(id), closureReason)
}

interface TaskApplicationJpaRepository : JpaRepository<TaskApplicationEntity, Long> {
    fun findByTaskIdAndFreelancerId(taskId: Long, freelancerId: Long): TaskApplicationEntity?
    fun findByTaskIdAndId(taskId: Long, id: Long): TaskApplicationEntity?
    fun existsByTaskId(taskId: Long): Boolean

    @Modifying(flushAutomatically = true)
    @Query(value = """
        INSERT INTO task_applications (task_id, freelancer_id, price, duration_days, terms, pricing_type)
        VALUES (:taskId, :freelancerId, :price, :durationDays, :terms, :pricingType)
        ON CONFLICT (task_id, freelancer_id) DO NOTHING
    """, nativeQuery = true)
    fun insertIfAbsent(taskId: Long, freelancerId: Long, price: Int, durationDays: Int?, terms: String, pricingType: String): Int

    @Modifying(flushAutomatically = true)
    @Query(value = "update task_applications set closure_reason = :reason where id = :id and closure_reason is null", nativeQuery = true)
    fun close(id: Long, reason: String): Int

    @Query("select a from TaskApplicationEntity a where a.freelancerId = :freelancerId order by a.createdAt desc nulls last, a.id desc")
    fun findForFreelancer(freelancerId: Long): List<TaskApplicationEntity>

    @Query("select a from TaskApplicationEntity a where a.taskId = :taskId order by a.createdAt desc nulls last, a.id desc")
    fun findForTask(taskId: Long): List<TaskApplicationEntity>

    @Query("select a.taskId, count(a) from TaskApplicationEntity a where a.taskId in :taskIds and a.closureReason is null group by a.taskId")
    fun countsForTasks(taskIds: List<Long>): List<Array<Any>>
}

@Repository
class TaskApplicationRepository(
    private val applications: TaskApplicationJpaRepository,
    private val tasks: TaskRepository,
    private val profiles: FreelancerProfileRepository,
    private val skills: ProfileSkillsRepository,
    private val conversations: ConversationRepository,
    private val entityManager: EntityManager,
) {
    fun insert(taskId: Long, freelancerId: Long, request: CreateTaskApplicationRequest): Boolean =
        applications.insertIfAbsent(
            taskId, freelancerId, request.price.intValueExact(), request.durationDays?.intValueExact(),
            request.terms.trim(), request.pricingType.name,
        ) == 1

    internal fun findByFreelancer(taskId: Long, freelancerId: Long): ApplicationIdentity? =
        applications.findByTaskIdAndFreelancerId(taskId, freelancerId)?.identity()

    internal fun findById(taskId: Long, applicationId: Long): ApplicationIdentity? =
        applications.findByTaskIdAndId(taskId, applicationId)?.identity()

    internal fun close(applicationId: Long, reason: ApplicationClosureReason) {
        applications.close(applicationId, reason.name)
        applications.findById(applicationId).ifPresent { entityManager.refresh(it) }
    }

    fun findMine(freelancerId: Long, selectedOnly: Boolean): List<MyTaskApplicationResponse> {
        val offers = applications.findForFreelancer(freelancerId)
        val tasksById = tasks.findAllById(offers.map { it.taskId }).associateBy { checkNotNull(it.id) }
        val conversationIds = conversations.findIds(offers.map { checkNotNull(it.id) })
        return offers.mapNotNull { offer ->
            val task = checkNotNull(tasksById[offer.taskId])
            val identity = offer.identity()
            if (selectedOnly && task.selectedApplicationId != identity.id) return@mapNotNull null
            val state = identity.state(task.status, task.selectedApplicationId)
            MyTaskApplicationResponse(
                identity.id, offer.taskId, task.title, task.status, offer.price, offer.pricingType,
                offer.durationDays, offer.terms, offer.createdAt, state,
                canWithdrawApplication(state, task.status), conversationIds[identity.id],
            )
        }
    }

    fun hasApplications(taskId: Long): Boolean = applications.existsByTaskId(taskId)

    fun countsForTasks(taskIds: List<Long>): Map<Long, Long> =
        if (taskIds.isEmpty()) emptyMap() else applications.countsForTasks(taskIds).associate {
            (it[0] as Number).toLong() to (it[1] as Number).toLong()
        }

    fun findByTaskId(taskId: Long, taskStatus: TaskStatus, selectedId: Long?): List<TaskApplicationResponse> {
        val offers = applications.findForTask(taskId)
        val profilesById = profiles.findAllById(offers.map { it.freelancerId }).associateBy { it.userId }
        val skillsByUser = skills.listForUsers(offers.map { it.freelancerId })
        val conversationIds = conversations.findIds(offers.map { checkNotNull(it.id) })
        return offers.map { offer ->
            val identity = offer.identity()
            val profile = checkNotNull(profilesById[offer.freelancerId])
            TaskApplicationResponse(
                identity.id, offer.freelancerId, offer.price, offer.pricingType, offer.durationDays,
                offer.terms, offer.createdAt, FreelancerProfileResponse.from(profile, skillsByUser[offer.freelancerId].orEmpty()),
                identity.id == selectedId, identity.state(taskStatus, selectedId), conversationIds[identity.id],
            )
        }
    }
}
