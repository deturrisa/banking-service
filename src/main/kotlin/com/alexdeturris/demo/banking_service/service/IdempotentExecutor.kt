package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.springframework.stereotype.Component

@Component
class IdempotentExecutor(
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
) {
    fun <T> execute(
        requestId: String,
        operationType: OperationType,
        findCompleted: () -> T?,
        action: () -> T,
    ): T {
        findCompleted()?.let { return it }
        ensureNoConflict(requestId, operationType)
        return action()
    }

    fun <T> executeBatch(
        requestId: String,
        operationType: OperationType,
        findCompleted: () -> List<T>?,
        action: () -> List<T>,
    ): List<T> {
        findCompleted()?.takeIf { it.isNotEmpty() }?.let { return it }
        ensureNoConflict(requestId, operationType)
        return action()
    }

    private fun ensureNoConflict(
        requestId: String,
        operationType: OperationType,
    ) {
        val existingSnapshot = transactionSnapshotRepository.findByRequestId(requestId)
        if (existingSnapshot != null && existingSnapshot.operationType != operationType) {
            throw IdempotencyConflictException(
                errorCode = ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code,
                message = "requestId '$requestId' already used for ${existingSnapshot.operationType}",
            )
        }
    }
}
