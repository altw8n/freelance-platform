package com.freelanceplatform.backend.report

import com.freelanceplatform.backend.account.UserRepository
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api")
class ReportController(private val service: ReportService, private val users: UserRepository) {
    @GetMapping("/reports/mine")
    fun mine(@RequestParam(required = false) before: Long?, principal: Principal): ReportPage =
        service.mine(userId(principal), before)

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@RequestBody request: CreateReportRequest, principal: Principal): ReportResponse =
        service.create(userId(principal), request)

    @GetMapping("/operator/reports")
    fun queue(
        @RequestParam(required = false) status: ReportStatus?,
        @RequestParam(required = false) category: ReportCategory?,
        @RequestParam(required = false) before: Long?,
        principal: Principal,
    ): ReportPage = service.queue(userId(principal), status, category, before)

    @GetMapping("/operator/reports/{id}")
    fun detail(@PathVariable id: Long, principal: Principal): OperatorReport = service.detail(userId(principal), id)

    @PutMapping("/operator/reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun update(@PathVariable id: Long, @RequestBody request: UpdateReportRequest, principal: Principal) =
        service.update(userId(principal), id, request)

    @PostMapping("/operator/reports/{id}/context")
    fun context(@PathVariable id: Long, principal: Principal): List<ReportContextMessage> =
        service.context(userId(principal), id)

    @PutMapping("/operator/reports/{id}/hide-review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun hideReview(@PathVariable id: Long, @RequestBody request: HideReviewRequest, principal: Principal) =
        service.hideReview(userId(principal), id, request)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

    private fun userId(principal: Principal): Long =
        users.findByEmail(principal.name)?.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
}
