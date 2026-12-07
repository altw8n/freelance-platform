package com.freelanceplatform.backend.profile

import java.net.URI
import java.net.URISyntaxException
import java.time.Instant
import java.util.Locale
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class PortfolioService(
    private val profiles: FreelancerProfileRepository,
    private val projects: PortfolioProjectRepository,
) {
    private val localSuffixes = setOf("localhost", "local", "internal", "lan", "home", "test", "invalid", "example", "onion", "arpa")
    private val publicDomain = Regex("""(?:[a-z0-9-]+\.)+[a-z][a-z0-9-]*""")

    @Transactional(readOnly = true)
    fun list(ownerId: Long): List<PortfolioProjectResponse> =
        projects.findAllByOwnerIdOrderByIdDesc(ownerId).map(PortfolioProjectResponse::from)

    @Transactional
    fun create(ownerId: Long, request: PortfolioProjectRequest): PortfolioProjectResponse {
        lockProfile(ownerId)
        val now = Instant.now()
        val project = projects.save(
            PortfolioProject(
                ownerId, request.title.trim(), request.type, request.description.trim(),
                request.contribution.trim(), validateLink(request.projectUrl), now, now,
            ),
        )
        return PortfolioProjectResponse.from(project)
    }

    @Transactional
    fun update(ownerId: Long, id: Long, request: PortfolioProjectRequest): PortfolioProjectResponse {
        lockProfile(ownerId)
        val project = ownedProject(ownerId, id)
        project.projectUrl = validateLink(request.projectUrl)
        project.title = request.title.trim()
        project.type = request.type
        project.description = request.description.trim()
        project.contribution = request.contribution.trim()
        project.updatedAt = Instant.now()
        return PortfolioProjectResponse.from(project)
    }

    @Transactional
    fun delete(ownerId: Long, id: Long) {
        lockProfile(ownerId)
        projects.delete(ownedProject(ownerId, id))
    }

    private fun lockProfile(ownerId: Long) {
        if (profiles.findLockedByUserId(ownerId) == null) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Сначала сохраните профиль")
        }
    }

    private fun ownedProject(ownerId: Long, id: Long): PortfolioProject =
        projects.findByIdAndOwnerId(id, ownerId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Проект недоступен")

    private fun validateLink(value: String?): String? {
        val url = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = try {
            URI(url)
        } catch (_: URISyntaxException) {
            null
        }
        val host = uri?.host?.lowercase(Locale.ROOT)?.trimEnd('.')
        if (uri?.scheme?.equals("https", ignoreCase = true) != true || uri.userInfo != null ||
            host == null || !publicDomain.matches(host) || host.substringAfterLast('.') in localSuffixes ||
            uri.port !in -1..65535
        ) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите публичную ссылку, начинающуюся с https://")
        }
        return url
    }
}
