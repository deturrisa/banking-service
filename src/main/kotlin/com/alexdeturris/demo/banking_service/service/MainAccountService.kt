package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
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
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional
    fun create(request: MainAccountCreationRequest): MainAccount =
        with(request) {
            logger.info("Account creation requested at: $clientTimestamp")
            validateRequest()
            validateIdempotencyKey()
            repository
                .findByRequestId(requestId)
                ?.let { existing ->
                    logger.warn("Duplicate requestId: $requestId, returning original result")
                    MainAccount.from(existing)
                }
                ?: MainAccountEntity
                    .from(request, clock.instant())
                    .run(repository::save)
                    .also { logger.info("Account successfully persisted to db") }
                    .run(MainAccount::from)
                    .also { transactionService.postMainAccountCreationTransaction(requestId, it, amount) }
        }

    private fun MainAccountCreationRequest.validateRequest() = validationService.validate(this)

    private fun MainAccountCreationRequest.validateIdempotencyKey() {
        val existingSnapshot = transactionSnapshotRepository.findByRequestId(requestId)
        if (existingSnapshot != null && existingSnapshot.operationType != OperationType.CREATE_MAIN_ACCOUNT) {
            throw IdempotencyConflictException(
                errorCode = ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code,
                message = "requestId '$requestId' already used for ${existingSnapshot.operationType}",
            )
        }
    }
}
