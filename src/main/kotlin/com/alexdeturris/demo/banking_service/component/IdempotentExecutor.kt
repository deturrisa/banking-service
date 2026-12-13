package com.alexdeturris.demo.banking_service.component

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

    private fun ensureNoConflict(
        requestId: String,
        operationType: OperationType,
    ) {
        val conflictingOperationType =
            transactionSnapshotRepository
                .findAllByRequestId(requestId)
                .firstOrNull { it.operationType != operationType }
                ?.operationType
        if (conflictingOperationType != null) {
            throw IdempotencyConflictException(
                errorCode = ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code,
                message = "requestId '$requestId' already used for $conflictingOperationType",
            )
        }
    }
}
