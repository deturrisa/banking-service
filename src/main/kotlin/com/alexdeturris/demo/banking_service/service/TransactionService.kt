package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.slf4j.LoggerFactory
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
    private val logger = LoggerFactory.getLogger(TransactionService::class.java)

    fun postMainAccountCreationTransaction(
        requestId: String,
        account: MainAccount,
        amount: BigDecimal?,
    ) {
        logger.info("Posting transaction for operation ${OperationType.CREATE_MAIN_ACCOUNT} with requestId: $requestId")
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
        logger.info("Successfully posted transaction for operation ${OperationType.CREATE_MAIN_ACCOUNT}")
    }

    fun postGoalAccountCreationTransactions(
        requestId: String,
        account: GoalAccount,
        mainAccountId: UUID,
        amount: BigDecimal?,
    ): List<TransactionSnapshot>? {
        logger.info(
            "Posting transactions for operation ${OperationType.CREATE_GOAL_ACCOUNT} with requestId: $requestId",
        )
        return idempotentExecutor.executeBatch(
            requestId = requestId,
            operationType = OperationType.CREATE_GOAL_ACCOUNT,
            findCompleted = {
                listOfNotNull(
                    transactionSnapshotRepository.findByRequestId(requestId),
                    transactionSnapshotRepository.findByRequestId("$requestId-DEBIT"),
                )
            },
            action = {
                val credit =
                    TransactionSnapshot(
                        id = UUID.randomUUID(),
                        type = TransactionType.CREDIT,
                        accountId = account.id,
                        amount = amount ?: BigDecimal.ZERO,
                        operationType = OperationType.CREATE_GOAL_ACCOUNT,
                        status = TransactionStatus.COMPLETED,
                        requestId = requestId,
                        timestamp = clock.instant(),
                    )
                val debit =
                    amount?.let {
                        TransactionSnapshot(
                            id = UUID.randomUUID(),
                            type = TransactionType.DEBIT,
                            accountId = mainAccountId,
                            amount = it,
                            operationType = OperationType.CREATE_GOAL_ACCOUNT,
                            status = TransactionStatus.COMPLETED,
                            requestId = "$requestId-DEBIT",
                            timestamp = clock.instant(),
                        )
                    }
                transactionSnapshotRepository.saveAll(listOfNotNull(credit, debit))
            },
        )
    }
}
