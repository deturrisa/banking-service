package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.config.CurrencyProperties
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class GoalAccountService(
    private val clock: Clock,
    private val repository: GoalAccountRepository,
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
    private val idempotentExecutor: IdempotentExecutor,
    private val validationService: ValidationService,
    private val transactionService: TransactionService,
    private val currencyProperties: CurrencyProperties,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional
    fun create(request: GoalAccountCreationRequest): GoalAccount =
        with(request) {
            logger.info("Goal account creation requested at: $clientTimestamp")
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.CREATE_GOAL_ACCOUNT,
                findCompleted = { findGoalAccountByRequestId() },
                action = {
                    validateRequest()
                    GoalAccountEntity
                        .from(request, clock.instant())
                        .run(repository::save)
                        .also { logger.info("Goal account successfully persisted to db") }
                        .run(GoalAccount::from)
                        .also { account ->
                            mimicFxExchangeForFxGoalAccount()
                            transactionService.postGoalAccountCreationTransactions(
                                requestId,
                                account,
                                mainAccountId,
                                initialBalance,
                            )
                        }
                },
            )
        }

    private fun GoalAccountCreationRequest.validateRequest() = validationService.validate(this)

    private fun GoalAccountCreationRequest.findGoalAccountByRequestId(): GoalAccount? =
        repository.findByRequestId(requestId)?.let { existing ->
            logger.warn("Duplicate requestId: $requestId, returning original result")
            GoalAccount.from(existing)
        }

    private fun GoalAccountCreationRequest.mimicFxExchangeForFxGoalAccount() {
        if (denomination != currencyProperties.base) {
            logger.info(
                "Customer requested FX Goal Account, requesting FX Quote for denomination: '$denomination'",
            )
        }
    }
}
