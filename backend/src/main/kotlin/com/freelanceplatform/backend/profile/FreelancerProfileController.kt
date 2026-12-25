package com.freelanceplatform.backend.profile

import com.freelanceplatform.backend.account.AccountPrincipal
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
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
    private val portfolio: PortfolioService,
) {
    @GetMapping("/me")
    fun getMyProfile(@AuthenticationPrincipal principal: AccountPrincipal): FreelancerProfileResponse =
        profileService.getProfile(principal.userId)

    @PutMapping("/me")
    fun saveMyProfile(
        @AuthenticationPrincipal principal: AccountPrincipal,
        @Valid @RequestBody request: FreelancerProfileRequest,
    ): FreelancerProfileResponse =
        profileService.saveProfile(principal.userId, request)

    @GetMapping("/{id}")
    fun getPublicProfile(@PathVariable("id") id: Long): PublicFreelancerProfileResponse =
        profileService.getPublicProfile(id)

    @GetMapping("/me/projects")
    fun listMyProjects(@AuthenticationPrincipal principal: AccountPrincipal): List<PortfolioProjectResponse> =
        portfolio.list(principal.userId)

    @PostMapping("/me/projects")
    @ResponseStatus(HttpStatus.CREATED)
    fun createProject(
        @AuthenticationPrincipal principal: AccountPrincipal,
        @Valid @RequestBody request: PortfolioProjectRequest,
    ): PortfolioProjectResponse = portfolio.create(principal.userId, request)

    @PutMapping("/me/projects/{id}")
    fun editProject(
        @AuthenticationPrincipal principal: AccountPrincipal,
        @PathVariable("id") id: Long,
        @Valid @RequestBody request: PortfolioProjectRequest,
    ): PortfolioProjectResponse = portfolio.update(principal.userId, id, request)

    @DeleteMapping("/me/projects/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteProject(@AuthenticationPrincipal principal: AccountPrincipal, @PathVariable("id") id: Long) =
        portfolio.delete(principal.userId, id)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleProfileError(error: ResponseStatusException): ProblemDetail = error.body

}
