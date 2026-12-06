package com.freelanceplatform.backend.task

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock

interface TaskRepository : JpaRepository<Task, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findByIdAndCustomerId(id: Long, customerId: Long): Task?

    fun findAllByStatus(status: TaskStatus): List<Task>

    fun findByIdAndStatus(id: Long, status: TaskStatus): Task?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedByIdAndStatus(id: Long, status: TaskStatus): Task?

    fun findAllByCustomerIdOrderByIdDesc(customerId: Long): List<Task>
}
