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
    fun createDraft(customerId: Long, title: String?, description: String?): Task {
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
            ),
        )
    }

    @Transactional
    fun publishTask(taskId: Long, customerId: Long): Task {
        val task = requireNotNull(taskRepository.findByIdAndCustomerId(taskId, customerId)) {
            "Task not found for this customer"
        }
        task.publish()
        return task
    }


    @Transactional(readOnly = true)
    fun listPublishedTasks(): List<Task>{
        return taskRepository.findAllByStatus(TaskStatus.PUBLISHED)
    }
}
