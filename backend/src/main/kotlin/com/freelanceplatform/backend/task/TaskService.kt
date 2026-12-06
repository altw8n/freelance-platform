package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class TaskService(
    private val userRepository: UserRepository,
    private val taskRepository: TaskRepository,
) {
    @Transactional
    fun createDraft(customerId: Long, title: String?, description: String?, budget: TaskBudget? = null): Task {
        val customer = requireNotNull(userRepository.findByIdOrNull(customerId)) {
            "Customer not found"
        }
        require(customer.role == UserRole.CUSTOMER) {
            "Only customers can create tasks"
        }
        val draftTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val draftDescription = description?.trim()?.takeIf { it.isNotEmpty() }
        require(draftTitle != null || draftDescription != null) {
            "A draft needs a title or a description"
        }
        require(draftTitle == null || draftTitle.length <= 255) {
            "The title must be at most 255 characters"
        }
        return taskRepository.save(
            Task(
                customerId = customerId,
                title = draftTitle,
                description = draftDescription,
            ).also { task -> budget?.let(task::updateBudget) },
        )
    }

    @Transactional
    fun publishTask(taskId: Long, customerId: Long): Task {
        val task = taskRepository.findByIdAndCustomerId(taskId, customerId)
            ?: throw TaskNotFoundException()
        task.publish()
        return task
    }


    @Transactional(readOnly = true)
    fun listPublishedTasks(): List<Task>{
        return taskRepository.findAllByStatus(TaskStatus.PUBLISHED)
    }

    @Transactional(readOnly = true)
    fun listCustomerTasks(customerId: Long): List<Task> =
        taskRepository.findAllByCustomerIdOrderByIdDesc(customerId)

    @Transactional(readOnly = true)
    fun getPublishedTask(taskId: Long): Task =
        taskRepository.findByIdAndStatus(taskId, TaskStatus.PUBLISHED)
            ?: throw TaskNotFoundException()

    @Transactional
    fun updateDraft(
        taskId: Long,
        customerId: Long,
        title: String?,
        description: String?,
        budget: TaskBudget? = null,
    ): Task {
        val task = taskRepository.findByIdAndCustomerId(taskId, customerId) ?: throw TaskNotFoundException()

        if (task.status != TaskStatus.DRAFT) {
            throw TaskEditConflictException("Only drafts can be edited")
        }

        val updatedTitle = (title ?: task.title)?.trim()?.takeIf { it.isNotEmpty() }
        val updatedDescription =
            (description ?: task.description)?.trim()?.takeIf { it.isNotEmpty() }

        require(updatedTitle != null || updatedDescription != null) {
            "A draft needs a title or a description"
        }
        require(updatedTitle == null || updatedTitle.length <= 255) {
            "The title must be at most 255 characters"
        }
        task.title = updatedTitle
        task.description = updatedDescription
        budget?.let(task::updateBudget)
        return task
    }
}
