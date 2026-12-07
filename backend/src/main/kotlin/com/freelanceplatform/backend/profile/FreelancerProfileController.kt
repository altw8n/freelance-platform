package com.freelanceplatform.backend.profile

import com.freelanceplatform.backend.account.UserRepository
import jakarta.validation.Valid
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/freelancer-profiles")
class FreelancerProfileController(
    private val profileService: FreelancerProfileService,
    private val userRepository: UserRepository,
    private val portfolio: PortfolioService,
) {
    @GetMapping("/me")
    fun getMyProfile(principal: Principal): FreelancerProfileResponse =
        profileService.getProfile(currentUserId(principal))

    @PutMapping("/me")
    fun saveMyProfile(
        principal: Principal,
        @Valid @RequestBody request: FreelancerProfileRequest,
    ): FreelancerProfileResponse =
        profileService.saveProfile(currentUserId(principal), request)

    @GetMapping("/{id}")
    fun getPublicProfile(@PathVariable("id") id: Long): PublicFreelancerProfileResponse =
        profileService.getPublicProfile(id)

    @GetMapping("/me/projects")
    fun listMyProjects(principal: Principal): List<PortfolioProjectResponse> =
        portfolio.list(currentUserId(principal))

    @PostMapping("/me/projects")
    @ResponseStatus(HttpStatus.CREATED)
    fun createProject(
        principal: Principal,
        @Valid @RequestBody request: PortfolioProjectRequest,
    ): PortfolioProjectResponse = portfolio.create(currentUserId(principal), request)

    @PutMapping("/me/projects/{id}")
    fun editProject(
        principal: Principal,
        @PathVariable("id") id: Long,
        @Valid @RequestBody request: PortfolioProjectRequest,
    ): PortfolioProjectResponse = portfolio.update(currentUserId(principal), id, request)

    @DeleteMapping("/me/projects/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteProject(principal: Principal, @PathVariable("id") id: Long) =
        portfolio.delete(currentUserId(principal), id)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleProfileError(error: ResponseStatusException): ProblemDetail = error.body

    private fun currentUserId(principal: Principal): Long {
        val user = userRepository.findByEmail(principal.name)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)

        return checkNotNull(user.id)
    }
}
