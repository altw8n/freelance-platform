package com.freelanceplatform.backend.review

import com.freelanceplatform.backend.agreement.AgreementRepository
import com.freelanceplatform.backend.order.OrderEventKind
import com.freelanceplatform.backend.order.OrderRepository
import com.freelanceplatform.backend.profile.FreelancerProfileRepository
import com.freelanceplatform.backend.task.TaskRepository
import com.freelanceplatform.backend.task.TaskStatus
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class ReviewService(
    private val reviews: ReviewRepository,
    private val tasks: TaskRepository,
    private val agreements: AgreementRepository,
    private val profiles: FreelancerProfileRepository,
    private val orders: OrderRepository,
) {
    @Transactional
    fun create(taskId: Long, authorId: Long, request: CreateReviewRequest): OrderReview {
        val task = tasks.findByIdAndCustomerId(taskId, authorId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ недоступен.")
        if (task.status != TaskStatus.COMPLETED) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Отзыв доступен после приёмки работы.")
        }
        val rating = try { request.rating.intValueExact() } catch (_: ArithmeticException) { 0 }
        if (rating !in 1..5) invalid("Поставьте целую оценку от 1 до 5.")
        val comment = request.comment.trim()
        if ('\u0000' in comment || comment.codePointCount(0, comment.length) !in 1..2000) {
            invalid("Введите текст отзыва от 1 до 2000 символов.")
        }
        reviews.findForTask(taskId)?.let {
            if (it.review.rating == rating && it.review.comment == comment) return it
            throw ResponseStatusException(HttpStatus.CONFLICT, "Отзыв по этому заказу уже опубликован.")
        }
        val attempt = agreements.findCurrent(taskId, authorId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ недоступен.")
        val review = reviews.insert(taskId, attempt.summary.id, authorId, attempt.freelancerId, rating, comment)
        orders.record(taskId, attempt.summary.id, authorId, OrderEventKind.REVIEW_PUBLISHED)
        return review
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun profile(freelancerId: Long, before: Long?, limit: Int): ProfileReviews {
        if (!profiles.existsById(freelancerId)) throw ResponseStatusException(HttpStatus.NOT_FOUND, "Профиль недоступен.")
        if ((before != null && before < 1) || limit !in 1..50) invalid("Недействительный указатель страницы отзывов.")
        return reviews.profile(freelancerId, before ?: Long.MAX_VALUE, limit)
    }

    private fun invalid(message: String): Nothing = throw ResponseStatusException(HttpStatus.BAD_REQUEST, message)
}
