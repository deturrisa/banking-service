package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.AccountTypeResolver
import com.alexdeturris.demo.banking_service.component.IdempotentExecutor
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.maskCustomerId
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class TransferService(
    private val validationService: ValidationService,
    private val transactionService: TransactionService,
    private val idempotentExecutor: IdempotentExecutor,
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
    private val accountTypeResolver: AccountTypeResolver,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional
    fun transfer(request: TransferRequest): TransactionSnapshot =
        with(request) {
            logger.info(
                "Transfer requested at: $clientTimestamp for customer: ${customerId.maskCustomerId()}",
            )
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.TRANSFER,
                findCompleted = { findTransferByRequestId() },
                action = {
                    accountTypeResolver.lock(sourceAccountId)
                    validationService.validate(request)
                    mimicFxExchangeForFxTransfer(destinationDenomination())
                    transactionService.postTransferTransactions(
                        requestId,
                        sourceAccountId,
                        destinationAccountId,
                        amount,
                    )
                },
            )
        }

    private fun TransferRequest.destinationDenomination(): String? =
        accountTypeResolver.resolve(destinationAccountId)?.denomination

    private fun TransferRequest.findTransferByRequestId(): TransactionSnapshot? =
        transactionSnapshotRepository
            .findAllByRequestIdAndOperationType(requestId, OperationType.TRANSFER)
            .firstOrNull { it.type == TransactionType.DEBIT }
            ?.also { logger.warn("Duplicate requestId: $requestId, returning original result") }

    private fun TransferRequest.mimicFxExchangeForFxTransfer(destinationDenomination: String?) {
        if (denomination != destinationDenomination) {
            logger.info(
                "Customer requested FX transfer, requesting FX Quote for denomination: '$denomination'",
            )
        }
    }
}
