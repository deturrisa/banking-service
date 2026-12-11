package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate

@Component
class IdempotentPhaseRunner(
    transactionManager: PlatformTransactionManager,
    private val snapshotRepository: TransactionSnapshotRepository,
) {
    private val tx = TransactionTemplate(transactionManager).apply {
        propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
    }

    fun <T> idempotent(
        requestId: String,
        operationType: OperationType,
        resolvePrevious: (TransactionSnapshot) -> T,
        block: IdempotentContext.() -> T,
    ): T {
        val existing = snapshotRepository.findByRequestId(requestId)
        if (existing != null) {
            if (existing.operationType != operationType) {
                throw IllegalArgumentException(
                    "requestId '$requestId' already used for ${existing.operationType}, " +
                        "cannot reuse for $operationType",
                )
            }
            return resolvePrevious(existing)
        }

        val context = IdempotentContext(
            requestId = requestId,
            operationType = operationType,
            phaseRunner = this,
        )
        return context.block()
    }

    fun <R> run(
        phaseIdentifier: String,
        transactional: Boolean = true,
        block: () -> R,
    ): R {
        if (!transactional) {
            return block()
        }

        return tx.execute { block() }
            ?: error("Phase '$phaseIdentifier' returned null")
    }
}

class IdempotentContext(
    val requestId: String,
    val operationType: OperationType,
    private val phaseRunner: IdempotentPhaseRunner,
) {
    fun <R> runInPhase(
        phaseIdentifier: String,
        transactional: Boolean = true,
        block: IdempotentContext.() -> R,
    ): R = phaseRunner.run(phaseIdentifier, transactional) {
        block(this)
    }

    @JvmName("runInPhaseUnit")
    fun runInPhase(
        phaseIdentifier: String,
        transactional: Boolean = true,
        block: IdempotentContext.() -> Unit,
    ): IdempotentContext {
        phaseRunner.run(phaseIdentifier, transactional) {
            block(this)
        }
        return this
    }

    fun alsoInPhase(
        phaseIdentifier: String,
        transactional: Boolean = true,
        block: IdempotentContext.() -> Unit,
    ): IdempotentContext {
        runInPhase(phaseIdentifier, transactional, block)
        return this
    }
}
