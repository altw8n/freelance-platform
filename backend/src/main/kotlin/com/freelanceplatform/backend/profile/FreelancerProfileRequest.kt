package com.freelanceplatform.backend.profile

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class FreelancerProfileRequest(
    @field:NotBlank(message = "Укажите имя")
    @field:Size(max = 100)
    val firstName: String,

    @field:NotBlank(message = "Укажите фамилию")
    @field:Size(max = 100)
    val lastName: String,

    @field:Size(max = 100)
    val middleName: String? = null,

    @field:Size(max = 255)
    val university: String? = null,

    @field:Size(max = 255)
    val githubUrl: String? = null,

    @field:Size(max = 2000)
    val about: String? = null,

    @field:Size(max = 120)
    val specialization: String? = null,

    @field:Size(max = 20)
    val skills: List<String?>? = null,
)
