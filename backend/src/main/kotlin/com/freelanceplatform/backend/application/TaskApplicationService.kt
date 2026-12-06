package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.profile.FreelancerProfileRepository
import com.freelanceplatform.backend.task.TaskRepository
import com.freelanceplatform.backend.task.TaskStatus
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class TaskApplicationService(
    private val tasks: TaskRepository,
    private val profiles: FreelancerProfileRepository,
    private val applications: TaskApplicationRepository,
) {
    @Transactional(readOnly = true)
    fun stateForFreelancer(taskId: Long, freelancerId: Long): TaskApplicationState =
        when {
            applications.exists(taskId, freelancerId) -> TaskApplicationState.SENT
            !profiles.existsById(freelancerId) -> TaskApplicationState.PROFILE_REQUIRED
            else -> TaskApplicationState.AVAILABLE
        }

    @Transactional
    fun create(
        taskId: Long,
        freelancerId: Long,
        request: CreateTaskApplicationRequest,
    ) {
        val task = tasks.findByIdOrNull(taskId)
        if (task?.status != TaskStatus.PUBLISHED) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Задача недоступна")
        }

        if (!profiles.existsById(freelancerId)) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Перед отправкой отклика заполните профиль",
            )
        }

        if (!applications.insert(taskId, freelancerId, request)) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Вы уже откликнулись на эту задачу",
            )
        }
    }

    @Transactional(readOnly = true)
    fun listForCustomer(taskId: Long, customerId: Long): List<TaskApplicationResponse> {
        val task = tasks.findByIdOrNull(taskId)
        if (task?.status != TaskStatus.PUBLISHED || task.customerId != customerId) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Задача недоступна")
        }

        return applications.findByTaskId(taskId)
    }
}
