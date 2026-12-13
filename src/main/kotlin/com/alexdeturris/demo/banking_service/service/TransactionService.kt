package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.toScale2
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.time.Clock
import java.util.UUID

@Service
class TransactionService(
    private val clock: Clock,
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    fun postMainAccountCreationTransaction(
        requestId: String,
        account: MainAccount,
        amount: BigDecimal?,
    ) {
        logger.info("Posting transaction for operation ${OperationType.CREATE_MAIN_ACCOUNT} with requestId: $requestId")
        logger.debug(
            "Persisting {} snapshot for account: {}",
            TransactionType.CREDIT,
            account.id,
        )
        transactionSnapshotRepository.save(
            TransactionSnapshot(
                id = UUID.randomUUID(),
                type = TransactionType.CREDIT,
                accountId = account.id,
                amount = (amount ?: BigDecimal.ZERO).toScale2(),
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                status = TransactionStatus.COMPLETED,
                requestId = requestId,
                timestamp = clock.instant(),
            ),
        )
        logger.info("Successfully posted transaction for operation ${OperationType.CREATE_MAIN_ACCOUNT}")
    }

    fun postDepositTransaction(
        requestId: String,
        accountId: UUID,
        amount: BigDecimal,
    ): TransactionSnapshot {
        logger.info("Posting transaction for operation ${OperationType.DEPOSIT} with requestId: $requestId")
        logger.debug(
            "Persisting {} snapshot for account: {}",
            TransactionType.CREDIT,
            accountId,
        )
        return transactionSnapshotRepository
            .save(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.CREDIT,
                    accountId = accountId,
                    amount = amount.toScale2(),
                    operationType = OperationType.DEPOSIT,
                    status = TransactionStatus.COMPLETED,
                    requestId = requestId,
                    timestamp = clock.instant(),
                ),
            ).also { logger.info("Successfully posted transaction for operation ${OperationType.DEPOSIT}") }
    }

    fun postWithdrawTransaction(
        requestId: String,
        accountId: UUID,
        amount: BigDecimal,
    ): TransactionSnapshot {
        logger.info("Posting transaction for operation ${OperationType.WITHDRAW} with requestId: $requestId")
        logger.debug(
            "Persisting {} snapshot for account: {}",
            TransactionType.DEBIT,
            accountId,
        )
        return transactionSnapshotRepository
            .save(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.DEBIT,
                    accountId = accountId,
                    amount = amount.toScale2(),
                    operationType = OperationType.WITHDRAW,
                    status = TransactionStatus.COMPLETED,
                    requestId = requestId,
                    timestamp = clock.instant(),
                ),
            ).also { logger.info("Successfully posted transaction for operation ${OperationType.WITHDRAW}") }
    }

    fun postGoalAccountCreationTransactions(
        requestId: String,
        account: GoalAccount,
        amount: BigDecimal?,
    ) {
        logger.info(
            "Posting transactions for operation ${OperationType.CREATE_GOAL_ACCOUNT} with requestId: $requestId",
        )
        val normalizedAmount = amount?.toScale2()
        logger.debug(
            "Persisting {} snapshot for account: {}",
            TransactionType.CREDIT,
            account.id,
        )
        val credit =
            TransactionSnapshot(
                id = UUID.randomUUID(),
                type = TransactionType.CREDIT,
                accountId = account.id,
                amount = normalizedAmount ?: BigDecimal.ZERO.toScale2(),
                operationType = OperationType.CREATE_GOAL_ACCOUNT,
                status = TransactionStatus.COMPLETED,
                requestId = requestId,
                timestamp = clock.instant(),
            )
        normalizedAmount?.let {
            logger.debug(
                "Persisting {} snapshot for account: {}",
                TransactionType.DEBIT,
                account.mainAccountId,
            )
        }
        val debit =
            normalizedAmount?.let {
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.DEBIT,
                    accountId = account.mainAccountId,
                    amount = it,
                    operationType = OperationType.CREATE_GOAL_ACCOUNT,
                    status = TransactionStatus.COMPLETED,
                    requestId = "$requestId-DEBIT",
                    timestamp = clock.instant(),
                )
            }
        transactionSnapshotRepository.saveAll(listOfNotNull(credit, debit))
    }

    fun postTransferTransactions(
        requestId: String,
        sourceAccountId: UUID,
        destinationAccountId: UUID,
        amount: BigDecimal,
    ): TransactionSnapshot {
        logger.info("Posting transactions for operation ${OperationType.TRANSFER} with requestId: $requestId")
        logger.debug(
            "Persisting {} snapshot for source account: {}",
            TransactionType.DEBIT,
            sourceAccountId,
        )
        logger.debug(
            "Persisting {} snapshot for destination account: {}",
            TransactionType.CREDIT,
            destinationAccountId,
        )
        val transactionSnapshots =
            listOf(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.DEBIT,
                    accountId = sourceAccountId,
                    amount = amount.toScale2(),
                    operationType = OperationType.TRANSFER,
                    status = TransactionStatus.COMPLETED,
                    requestId = requestId,
                    timestamp = clock.instant(),
                ),
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.CREDIT,
                    accountId = destinationAccountId,
                    amount = amount.toScale2(),
                    operationType = OperationType.TRANSFER,
                    status = TransactionStatus.COMPLETED,
                    requestId = "$requestId-CREDIT",
                    timestamp = clock.instant(),
                ),
            )
        return transactionSnapshotRepository.saveAll(transactionSnapshots).first()
    }

    fun postGoalAccountCloseSweepTransactions(
        requestId: String,
        goalAccountId: UUID,
        mainAccountId: UUID,
        amount: BigDecimal,
    ) {
        logger.info("Posting transactions for operation ${OperationType.CLOSE_GOAL_ACCOUNT} with requestId: $requestId")
        logger.debug(
            "Persisting {} snapshot for goal account: {}",
            TransactionType.DEBIT,
            goalAccountId,
        )
        logger.debug(
            "Persisting {} snapshot for main account: {}",
            TransactionType.CREDIT,
            mainAccountId,
        )
        transactionSnapshotRepository.saveAll(
            listOf(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.DEBIT,
                    accountId = goalAccountId,
                    amount = amount.toScale2(),
                    operationType = OperationType.CLOSE_GOAL_ACCOUNT,
                    status = TransactionStatus.COMPLETED,
                    requestId = requestId,
                    timestamp = clock.instant(),
                ),
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.CREDIT,
                    accountId = mainAccountId,
                    amount = amount.toScale2(),
                    operationType = OperationType.CLOSE_GOAL_ACCOUNT,
                    status = TransactionStatus.COMPLETED,
                    requestId = "$requestId-DEBIT",
                    timestamp = clock.instant(),
                ),
            ),
        )
    }
}
