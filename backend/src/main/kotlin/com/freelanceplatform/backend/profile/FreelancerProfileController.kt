package com.freelanceplatform.backend.profile

import com.freelanceplatform.backend.account.UserRepository
import jakarta.validation.Valid
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/freelancer-profiles")
class FreelancerProfileController(
    private val profileService: FreelancerProfileService,
    private val userRepository: UserRepository,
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

    private fun currentUserId(principal: Principal): Long {
        val user = userRepository.findByEmail(principal.name)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)

        return checkNotNull(user.id)
    }
}