package com.freelanceplatform.backend.profile

import com.freelanceplatform.backend.common.publicHttpsLink
import java.time.Instant
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class PortfolioService(
    private val profiles: FreelancerProfileRepository,
    private val projects: PortfolioProjectRepository,
) {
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
                request.contribution.trim(), publicHttpsLink(request.projectUrl), now, now,
            ),
        )
        return PortfolioProjectResponse.from(project)
    }

    @Transactional
    fun update(ownerId: Long, id: Long, request: PortfolioProjectRequest): PortfolioProjectResponse {
        lockProfile(ownerId)
        val project = ownedProject(ownerId, id)
        project.projectUrl = publicHttpsLink(request.projectUrl)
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
}
