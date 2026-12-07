package com.freelanceplatform.backend.profile

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import org.springframework.data.jpa.repository.JpaRepository

enum class PortfolioProjectType { STUDY, PERSONAL, EXTERNAL }

@Entity
@Table(name = "portfolio_projects")
class PortfolioProject(
    @field:Column(name = "owner_id", nullable = false)
    var ownerId: Long,
    @field:Column(nullable = false, length = 150)
    var title: String,
    @field:Enumerated(EnumType.STRING)
    @field:Column(nullable = false, length = 16)
    var type: PortfolioProjectType,
    @field:Column(nullable = false, columnDefinition = "TEXT")
    var description: String,
    @field:Column(nullable = false, columnDefinition = "TEXT")
    var contribution: String,
    @field:Column(name = "project_url", length = 2048)
    var projectUrl: String?,
    @field:Column(name = "created_at", nullable = false)
    var createdAt: Instant,
    @field:Column(name = "updated_at", nullable = false)
    var updatedAt: Instant,
) {
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
}

interface PortfolioProjectRepository : JpaRepository<PortfolioProject, Long> {
    fun findByIdAndOwnerId(id: Long, ownerId: Long): PortfolioProject?
    fun findAllByOwnerIdOrderByIdDesc(ownerId: Long): List<PortfolioProject>
}
