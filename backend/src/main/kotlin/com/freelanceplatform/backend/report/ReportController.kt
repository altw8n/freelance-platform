package com.freelanceplatform.backend.report

import com.freelanceplatform.backend.account.AccountPrincipal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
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
class ReportController(private val service: ReportService) {
    @GetMapping("/reports/mine")
    fun mine(@RequestParam(required = false) before: Long?, @AuthenticationPrincipal principal: AccountPrincipal): ReportPage =
        service.mine(principal.userId, before)

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@RequestBody request: CreateReportRequest, @AuthenticationPrincipal principal: AccountPrincipal): ReportResponse =
        service.create(principal.userId, request)

    @GetMapping("/operator/reports")
    fun queue(
        @RequestParam(required = false) status: ReportStatus?,
        @RequestParam(required = false) category: ReportCategory?,
        @RequestParam(required = false) before: Long?,
        @AuthenticationPrincipal principal: AccountPrincipal,
    ): ReportPage = service.queue(principal.userId, status, category, before)

    @GetMapping("/operator/reports/{id}")
    fun detail(@PathVariable id: Long, @AuthenticationPrincipal principal: AccountPrincipal): OperatorReport = service.detail(principal.userId, id)

    @PutMapping("/operator/reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun update(@PathVariable id: Long, @RequestBody request: UpdateReportRequest, @AuthenticationPrincipal principal: AccountPrincipal) =
        service.update(principal.userId, id, request)

    @PostMapping("/operator/reports/{id}/context")
    fun context(@PathVariable id: Long, @AuthenticationPrincipal principal: AccountPrincipal): List<ReportContextMessage> =
        service.context(principal.userId, id)

    @PutMapping("/operator/reports/{id}/hide-review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun hideReview(@PathVariable id: Long, @RequestBody request: HideReviewRequest, @AuthenticationPrincipal principal: AccountPrincipal) =
        service.hideReview(principal.userId, id, request)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

}
