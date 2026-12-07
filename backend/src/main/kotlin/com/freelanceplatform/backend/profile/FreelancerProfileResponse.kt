package com.freelanceplatform.backend.profile

data class FreelancerProfileResponse(
    val firstName: String,
    val lastName: String,
    val middleName: String?,
    val university: String?,
    val githubUrl: String?,
    val about: String?,
    val specialization: String? = null,
    val skills: List<String> = emptyList(),
) {
    companion object {
        fun from(profile: FreelancerProfile, skills: List<String>): FreelancerProfileResponse =
            FreelancerProfileResponse(
                firstName = profile.firstName,
                lastName = profile.lastName,
                middleName = profile.middleName,
                university = profile.university,
                githubUrl = profile.githubUrl,
                about = profile.about,
                specialization = profile.specialization,
                skills = skills,
            )
    }
}
