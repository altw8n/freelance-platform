package com.freelanceplatform.backend.profile

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class ProfileSkillsRepository(private val database: JdbcClient) {
    fun list(userId: Long): List<String> =
        database.sql("SELECT skill FROM freelancer_skills WHERE user_id = :userId ORDER BY position")
            .param("userId", userId)
            .query { row, _ -> checkNotNull(row.getString("skill")) }
            .list()

    fun replace(userId: Long, skills: List<String>) {
        database.sql("DELETE FROM freelancer_skills WHERE user_id = :userId")
            .param("userId", userId)
            .update()
        skills.forEachIndexed { index, skill ->
            database.sql("INSERT INTO freelancer_skills (user_id, position, skill) VALUES (:userId, :position, :skill)")
                .param("userId", userId)
                .param("position", index)
                .param("skill", skill)
                .update()
        }
    }
}
