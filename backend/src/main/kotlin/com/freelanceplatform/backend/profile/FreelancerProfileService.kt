package com.freelanceplatform.backend.profile

import java.util.Locale
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class FreelancerProfileService(
    private val profileRepository: FreelancerProfileRepository,
    private val skillsRepository: ProfileSkillsRepository,
    private val portfolioRepository: PortfolioProjectRepository,
) {
    private val githubProfilePattern =
        Regex("""https://(?:www\.)?github\.com/[A-Za-z0-9][A-Za-z0-9-]{0,38}/?""")

    @Transactional(readOnly = true)
    fun getProfile(userId: Long): FreelancerProfileResponse {
        val profile = profileRepository.findByIdOrNull(userId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Профиль ещё не заполнен")

        return FreelancerProfileResponse.from(profile, skillsRepository.list(userId))
    }

    @Transactional(readOnly = true)
    fun getPublicProfile(userId: Long): PublicFreelancerProfileResponse =
        PublicFreelancerProfileResponse(
            profile = getProfile(userId),
            projects = portfolioRepository.findAllByOwnerIdOrderByIdDesc(userId).map(PortfolioProjectResponse::from),
        )

    @Transactional
    fun saveProfile(userId: Long, request: FreelancerProfileRequest): FreelancerProfileResponse {
        val githubUrl = optionalText(request.githubUrl)
        if (githubUrl != null && !githubProfilePattern.matches(githubUrl)) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Укажите ссылку на профиль GitHub в формате https://github.com/username",
            )
        }

        val skills = request.skills?.mapNotNull { it?.trim()?.replace(Regex("""(?U)\s+"""), " ") }
            ?.filter { it.isNotEmpty() }?.distinctBy { it.lowercase(Locale.ROOT) }
        if (skills?.any { it.length > 50 } == true) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Каждый навык должен содержать не более 50 символов")
        }
        val profile = FreelancerProfileResponse(
            firstName = request.firstName.trim(),
            lastName = request.lastName.trim(),
            middleName = optionalText(request.middleName),
            university = optionalText(request.university),
            githubUrl = githubUrl,
            about = optionalText(request.about),
            specialization = optionalText(request.specialization),
        )

        profileRepository.saveProfile(
            userId = userId,
            firstName = profile.firstName,
            lastName = profile.lastName,
            middleName = profile.middleName,
            university = profile.university,
            githubUrl = profile.githubUrl,
            about = profile.about,
            specialization = request.specialization?.trim(),
        )

        skills?.let { skillsRepository.replace(userId, it) }
        return getProfile(userId)
    }

    private fun optionalText(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }
}
