package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class TransferService(
    private val clock: Clock,
    private val mainAccountRepository: MainAccountRepository,
    private val goalAccountRepository: GoalAccountRepository,
    private val validationService: ValidationService,
    private val transactionService: TransactionService,
    private val idempotentExecutor: IdempotentExecutor,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional
    fun transfer(request: TransferRequest): TransactionSnapshot =
        TODO("BIG-170: idempotent two-leg transfer with pessimistic locking on the source account")

    private fun TransferRequest.mimicFxExchangeForFxTransfer(destinationDenomination: String) {
        if (denomination != destinationDenomination) {
            logger.info(
                "Customer requested FX transfer, requesting FX Quote for denomination: '$denomination'",
            )
        }
    }
}
