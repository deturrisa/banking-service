package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.model.TransferResult
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class TransferService(
    private val validationService: ValidationService,
    private val transactionService: TransactionService,
    private val idempotentExecutor: IdempotentExecutor,
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
    private val mainAccountRepository: MainAccountRepository,
    private val goalAccountRepository: GoalAccountRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional
    fun transfer(request: TransferRequest): TransferResult =
        with(request) {
            logger.info("Transfer requested at: $clientTimestamp")
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.TRANSFER,
                findCompleted = { findTransferByRequestId() },
                action = {
                    validateRequest()
                    lockAccountsInOrder(sourceAccountId, destinationAccountId)
                    transactionService.postTransferTransactions(
                        requestId = requestId,
                        sourceAccountId = sourceAccountId,
                        destinationAccountId = destinationAccountId,
                        amount = amount,
                    )
                },
            )
        }

    private fun TransferRequest.findTransferByRequestId(): TransferResult? {
        val debit =
            transactionSnapshotRepository.findByRequestIdAndOperationType(requestId, OperationType.TRANSFER)
                ?: return null
        val credit =
            transactionSnapshotRepository.findByRequestId("$requestId-CREDIT")
                ?: return null
        logger.warn("Duplicate requestId: $requestId, returning original transfer result")
        return TransferResult(debit = debit, credit = credit)
    }

    private fun TransferRequest.validateRequest() = validationService.validate(this)

    private fun lockAccountsInOrder(
        sourceAccountId: UUID,
        destinationAccountId: UUID,
    ) {
        val ordered = listOf(sourceAccountId, destinationAccountId).sortedBy { it.toString() }
        ordered.forEach { lockAccount(it) }
    }

    private fun lockAccount(accountId: UUID) {
        mainAccountRepository.findByIdForUpdate(accountId)
            ?: goalAccountRepository.findByIdForUpdate(accountId)
    }
}
