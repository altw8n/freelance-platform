package com.freelanceplatform.backend.profile

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.repository.query.Param

interface FreelancerProfileRepository : JpaRepository<FreelancerProfile, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedByUserId(userId: Long): FreelancerProfile?

    @Query(
        value = """
            SELECT EXISTS (
                SELECT 1 FROM freelancer_profiles p
                WHERE p.user_id = :userId
                    AND btrim(p.first_name) <> '' AND btrim(p.last_name) <> ''
                    AND EXISTS (SELECT 1 FROM freelancer_skills s WHERE s.user_id = p.user_id)
                    AND EXISTS (SELECT 1 FROM portfolio_projects w WHERE w.owner_id = p.user_id)
            )
        """,
        nativeQuery = true,
    )
    fun isReadyForApplications(@Param("userId") userId: Long): Boolean

    @Modifying
    @Query(
        value = """
            INSERT INTO freelancer_profiles
                (user_id, first_name, last_name, middle_name, university, github_url, about, specialization)
            VALUES
                (:userId, :firstName, :lastName, :middleName, :university, :githubUrl, :about,
                 NULLIF(CAST(:specialization AS VARCHAR), ''))
            ON CONFLICT (user_id) DO UPDATE SET
                first_name = EXCLUDED.first_name,
                last_name = EXCLUDED.last_name,
                middle_name = EXCLUDED.middle_name,
                university = EXCLUDED.university,
                github_url = EXCLUDED.github_url,
                about = EXCLUDED.about,
                specialization = CASE WHEN CAST(:specialization AS VARCHAR) IS NULL THEN freelancer_profiles.specialization
                    ELSE EXCLUDED.specialization END
        """,
        nativeQuery = true,
    )
    fun saveProfile(
        @Param("userId") userId: Long,
        @Param("firstName") firstName: String,
        @Param("lastName") lastName: String,
        @Param("middleName") middleName: String?,
        @Param("university") university: String?,
        @Param("githubUrl") githubUrl: String?,
        @Param("about") about: String?,
        @Param("specialization") specialization: String?,
    ): Int
}
