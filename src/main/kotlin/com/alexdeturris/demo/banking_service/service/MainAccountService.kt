package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.IdempotentExecutor
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.model.DepositRequest
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.WithdrawRequest
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.maskCustomerId
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class MainAccountService(
    private val clock: Clock,
    private val repository: MainAccountRepository,
    private val transactionService: TransactionService,
    private val validationService: ValidationService,
    private val idempotentExecutor: IdempotentExecutor,
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional
    fun create(request: MainAccountCreationRequest): MainAccount =
        with(request) {
            logger.info(
                "Account creation requested at: $clientTimestamp for customer: ${customerId.maskCustomerId()}",
            )
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                findCompleted = {
                    findAccountByRequestId()
                },
                action = {
                    validateRequest()
                    MainAccountEntity
                        .from(request, clock.instant())
                        .run(repository::save)
                        .also { logger.info("Account successfully persisted to db") }
                        .run(MainAccount::from)
                        .also { transactionService.postMainAccountCreationTransaction(requestId, it, amount) }
                },
            )
        }

    @Transactional
    fun deposit(request: DepositRequest): TransactionSnapshot =
        with(request) {
            logger.info("Deposit requested at: $clientTimestamp for customer: ${customerId.maskCustomerId()}")
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.DEPOSIT,
                findCompleted = { findDepositByRequestId() },
                action = {
                    validateRequest()
                    transactionService.postDepositTransaction(requestId, accountId, amount)
                },
            )
        }

    @Transactional
    fun withdraw(request: WithdrawRequest): TransactionSnapshot =
        with(request) {
            logger.info("Withdrawal requested at: $clientTimestamp for customer: ${customerId.maskCustomerId()}")
            idempotentExecutor.execute(
                requestId = requestId,
                operationType = OperationType.WITHDRAW,
                findCompleted = { findWithdrawByRequestId() },
                action = {
                    repository.lockById(accountId)
                    logger.debug("Lock acquired on main account: $accountId")
                    validateRequest()
                    transactionService.postWithdrawTransaction(requestId, accountId, amount)
                },
            )
        }

    private fun DepositRequest.findDepositByRequestId(): TransactionSnapshot? =
        transactionSnapshotRepository
            .findAllByRequestIdAndOperationType(requestId, OperationType.DEPOSIT)
            .firstOrNull()
            ?.also { logger.warn("Duplicate requestId: $requestId, returning original result") }

    private fun WithdrawRequest.findWithdrawByRequestId(): TransactionSnapshot? =
        transactionSnapshotRepository
            .findAllByRequestIdAndOperationType(requestId, OperationType.WITHDRAW)
            .firstOrNull()
            ?.also { logger.warn("Duplicate requestId: $requestId, returning original result") }

    private fun DepositRequest.validateRequest() = validationService.validate(this)

    private fun WithdrawRequest.validateRequest() = validationService.validate(this)

    private fun MainAccountCreationRequest.findAccountByRequestId(): MainAccount? =
        repository.findByRequestId(requestId)?.let { existing ->
            logger.warn("Duplicate requestId: $requestId, returning original result")
            MainAccount.from(existing)
        }

    private fun MainAccountCreationRequest.validateRequest() = validationService.validate(this)
}
