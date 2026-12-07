package com.freelanceplatform.backend.profile

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

data class PortfolioProjectRequest(
    @field:NotBlank @field:Size(max = 150)
    val title: String,
    val type: PortfolioProjectType,
    @field:NotBlank @field:Size(max = 2000)
    val description: String,
    @field:NotBlank @field:Size(max = 2000)
    val contribution: String,
    @field:Size(max = 2048)
    val projectUrl: String? = null,
)

data class PortfolioProjectResponse(
    val id: Long,
    val title: String,
    val type: PortfolioProjectType,
    val description: String,
    val contribution: String,
    val projectUrl: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(project: PortfolioProject) = PortfolioProjectResponse(
            id = checkNotNull(project.id),
            title = project.title,
            type = project.type,
            description = project.description,
            contribution = project.contribution,
            projectUrl = project.projectUrl,
            createdAt = project.createdAt,
            updatedAt = project.updatedAt,
        )
    }
}

data class PublicFreelancerProfileResponse(
    val profile: FreelancerProfileResponse,
    val projects: List<PortfolioProjectResponse>,
)
