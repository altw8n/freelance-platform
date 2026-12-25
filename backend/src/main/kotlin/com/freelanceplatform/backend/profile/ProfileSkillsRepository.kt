package com.freelanceplatform.backend.profile

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Embeddable
data class ProfileSkillId(
    @field:Column(name = "user_id") val userId: Long,
    @field:Column(name = "position") val position: Int,
) : Serializable

@Entity
@Table(name = "freelancer_skills")
class ProfileSkill(
    @field:EmbeddedId val id: ProfileSkillId,
    @field:Column(nullable = false) val skill: String,
)

interface ProfileSkillJpaRepository : JpaRepository<ProfileSkill, ProfileSkillId> {
    fun findAllByIdUserIdOrderByIdPosition(userId: Long): List<ProfileSkill>
    fun findAllByIdUserIdInOrderByIdUserIdAscIdPositionAsc(userIds: Collection<Long>): List<ProfileSkill>

}

@Repository
class ProfileSkillsRepository(private val skills: ProfileSkillJpaRepository) {
    fun list(userId: Long): List<String> =
        skills.findAllByIdUserIdOrderByIdPosition(userId).map { it.skill }

    fun listForUsers(userIds: Collection<Long>): Map<Long, List<String>> =
        if (userIds.isEmpty()) emptyMap() else skills.findAllByIdUserIdInOrderByIdUserIdAscIdPositionAsc(userIds)
            .groupBy({ it.id.userId }, { it.skill })

    fun replace(userId: Long, values: List<String>) {
        skills.deleteAll(skills.findAllByIdUserIdOrderByIdPosition(userId))
        skills.flush()
        skills.saveAll(values.mapIndexed { index, skill -> ProfileSkill(ProfileSkillId(userId, index), skill) })
    }
}
