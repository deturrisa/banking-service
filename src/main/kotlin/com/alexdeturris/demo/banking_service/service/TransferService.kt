package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.AccountTypeResolver
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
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
            logger.info("Transfer requested with requestId: {}", requestId)
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.TRANSFER,
                findCompleted = { findTransferByRequestId() },
                action = {
                    accountTypeResolver.lock(sourceAccountId)
                    validationService.validate(request)
                    logger.debug("Transfer validated for requestId: {}", requestId)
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
        transactionSnapshotRepository.findByRequestIdAndOperationType(requestId, OperationType.TRANSFER)?.also {
            logger.warn("Duplicate requestId: {}, returning original result", requestId)
        }

    private fun TransferRequest.mimicFxExchangeForFxTransfer(destinationDenomination: String?) {
        if (denomination != destinationDenomination) {
            logger.info(
                "FX transfer requested, requesting FX Quote for denomination: {}",
                denomination,
            )
        }
    }
}
