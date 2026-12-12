package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.Clock
import java.util.UUID

@Service
class TransactionService(
    private val clock: Clock,
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
    private val idempotentExecutor: IdempotentExecutor,
) {
    fun postMainAccountCreationTransaction(
        requestId: String,
        account: MainAccount,
        amount: BigDecimal?,
    ): TransactionSnapshot? =
        idempotentExecutor.execute(
            requestId = requestId,
            operationType = OperationType.CREATE_MAIN_ACCOUNT,
            findCompleted = { transactionSnapshotRepository.findByRequestId(requestId) },
            action = {
                with(account) {
                    transactionSnapshotRepository.save(
                        TransactionSnapshot(
                            id = UUID.randomUUID(),
                            type = TransactionType.CREDIT,
                            accountId = id,
                            amount = amount ?: BigDecimal.ZERO,
                            operationType = OperationType.CREATE_MAIN_ACCOUNT,
                            status = TransactionStatus.COMPLETED,
                            requestId = requestId,
                            timestamp = clock.instant(),
                        ),
                    )
                }
            },
        )
}
