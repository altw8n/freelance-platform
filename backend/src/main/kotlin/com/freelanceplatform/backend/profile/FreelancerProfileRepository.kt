package com.freelanceplatform.backend.profile

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface FreelancerProfileRepository : JpaRepository<FreelancerProfile, Long> {

    @Modifying
    @Query(
        value = """
            INSERT INTO freelancer_profiles
                (user_id, first_name, last_name, middle_name, university, github_url, about)
            VALUES
                (:userId, :firstName, :lastName, :middleName, :university, :githubUrl, :about)
            ON CONFLICT (user_id) DO UPDATE SET
                first_name = EXCLUDED.first_name,
                last_name = EXCLUDED.last_name,
                middle_name = EXCLUDED.middle_name,
                university = EXCLUDED.university,
                github_url = EXCLUDED.github_url,
                about = EXCLUDED.about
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
    ): Int
}
