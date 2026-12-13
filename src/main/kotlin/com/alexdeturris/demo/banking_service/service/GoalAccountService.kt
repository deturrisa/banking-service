package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.IdempotentExecutor
import com.alexdeturris.demo.banking_service.config.CurrencyProperties
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.GoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.maskCustomerId
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class GoalAccountService(
    private val clock: Clock,
    private val repository: GoalAccountRepository,
    private val idempotentExecutor: IdempotentExecutor,
    private val validationService: ValidationService,
    private val transactionService: TransactionService,
    private val currencyProperties: CurrencyProperties,
    private val balanceService: BalanceService,
    private val mainAccountRepository: MainAccountRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional
    fun create(request: GoalAccountCreationRequest): GoalAccount =
        with(request) {
            logger.info(
                "Goal account creation requested at: $clientTimestamp for customer: ${customerId.maskCustomerId()}",
            )
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.CREATE_GOAL_ACCOUNT,
                findCompleted = { findGoalAccountByRequestId() },
                action = {
                    mainAccountRepository.lockById(mainAccountId)
                    logger.debug("Lock acquired on main account: $mainAccountId")
                    validateRequest()
                    GoalAccountEntity
                        .from(request, clock.instant())
                        .run(repository::save)
                        .also { logger.info("Goal account successfully persisted to db") }
                        .run(GoalAccount::from)
                        .also { account ->
                            mimicFxExchangeForFxGoalAccount()
                            postGoalAccountCreationTransactions(account)
                        }
                },
            )
        }

    @Transactional
    fun close(request: GoalAccountCloseRequest): GoalAccount =
        with(request) {
            logger.info(
                "Goal account close requested at: $clientTimestamp for customer: ${customerId.maskCustomerId()}",
            )
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.CLOSE_GOAL_ACCOUNT,
                findCompleted = { findClosedGoalAccountByRequestId() },
                action = {
                    repository.lockById(goalAccountId)
                    logger.debug("Lock acquired on goal account: $goalAccountId")
                    validateRequest()
                    findGoalAccount(goalAccountId)
                        .run {
                            postGoalAccountCloseSweepTransactions(this)
                            repository.save(
                                apply {
                                    status = AccountStatus.CLOSED
                                    updatedAt = clock.instant()
                                },
                            )
                            logger.info("Goal account successfully closed")
                            GoalAccount.from(this)
                        }
                },
            )
        }

    private fun GoalAccountCloseRequest.validateRequest() = validationService.validate(this)

    private fun GoalAccountCloseRequest.findClosedGoalAccountByRequestId(): GoalAccount? =
        repository.findByRequestId(requestId)?.let { existing ->
            logger.warn("Duplicate requestId: $requestId, returning original result")
            GoalAccount.from(existing)
        }

    private fun findGoalAccount(goalAccountId: java.util.UUID) =
        repository.findById(goalAccountId).orElse(null)
            ?: throw RecordDoesNotExistException(
                errorCode = ErrorCode.GOAL_ACCOUNT_NOT_FOUND.code,
                message = "Goal account '$goalAccountId' does not exist",
            )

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

    private fun GoalAccountCloseRequest.postGoalAccountCloseSweepTransactions(goalAccount: GoalAccountEntity) {
        val balance = balanceService.getGoalAccountBalance(goalAccountId)
        transactionService.postGoalAccountCloseSweepTransactions(
            requestId,
            goalAccountId,
            goalAccount.mainAccountId,
            balance,
        )
    }

    private fun GoalAccountCreationRequest.postGoalAccountCreationTransactions(account: GoalAccount) {
        transactionService.postGoalAccountCreationTransactions(
            requestId,
            account,
            initialBalance,
        )
    }
}
