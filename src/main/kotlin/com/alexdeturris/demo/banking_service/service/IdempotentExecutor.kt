package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

@Component
class IdempotentExecutor(
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    fun <T> execute(
        requestId: String,
        operationType: OperationType,
        findCompleted: () -> T?,
        action: () -> T,
    ): T {
        logger.info("Executing operation {} with requestId: {}", operationType, requestId)
        findCompleted()?.let {
            logger.debug(
                "Completed operation {} already exists for requestId: {}, returning original result",
                operationType,
                requestId,
            )
            return it
        }
        ensureNoConflict(requestId, operationType)
        return action().also {
            logger.debug("Operation {} completed for requestId: {}", operationType, requestId)
        }
    }

    private fun ensureNoConflict(
        requestId: String,
        operationType: OperationType,
    ) {
        val existingSnapshot = transactionSnapshotRepository.findByRequestId(requestId)
        if (existingSnapshot != null && existingSnapshot.operationType != operationType) {
            logger.warn(
                "requestId {} already used for operation {}, rejecting operation {}",
                requestId,
                existingSnapshot.operationType,
                operationType,
            )
            throw IdempotencyConflictException(
                errorCode = ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code,
                message = "requestId '$requestId' already used for ${existingSnapshot.operationType}",
            )
        }
        logger.debug("No idempotency conflict for requestId: {}", requestId)
    }
}
