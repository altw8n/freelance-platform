package com.freelanceplatform.backend.profile

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table

@Entity
@Table(name = "freelancer_profiles")
class FreelancerProfile(
    @field:Id
    @field:Column(name = "user_id")
    var userId: Long,

    @field:Column(name = "first_name", nullable = false, length = 100)
    var firstName: String,

    @field:Column(name = "last_name", nullable = false, length = 100)
    var lastName: String,

    @field:Column(name = "middle_name", length = 100)
    var middleName: String?,

    var university: String?,

    @field:Column(name = "github_url")
    var githubUrl: String?,

    @field:Column(columnDefinition = "TEXT")
    var about: String?,

    @field:Column(length = 120)
    var specialization: String? = null,
)

