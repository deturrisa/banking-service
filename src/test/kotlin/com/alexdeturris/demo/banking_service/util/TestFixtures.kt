package com.alexdeturris.demo.banking_service.util

import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.model.DepositRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.model.WithdrawRequest
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

object TestFixtures {
    val TIMESTAMP: Instant = Instant.parse("2027-01-01T00:00:00Z")

    fun generateCustomerId(): String = (1..10).map { ('0'..'9').random() }.joinToString("")

    fun generateRequestId(): String = UUID.randomUUID().toString()

    fun generateGoalAccountEntity(
        request: GoalAccountCreationRequest = generateGoalAccountCreationRequest(),
        timestamp: Instant = TIMESTAMP,
        status: AccountStatus = AccountStatus.ACTIVE,
    ) = GoalAccountEntity.from(request, timestamp).also { it.status = status }

    fun generateGoalAccountCloseRequest(
        requestId: String = generateRequestId(),
        goalAccountId: UUID = UUID.randomUUID(),
        customerId: String = generateCustomerId(),
        clientTimestamp: Instant = Instant.now(),
    ) = GoalAccountCloseRequest(
        requestId = requestId,
        goalAccountId = goalAccountId,
        customerId = customerId,
        clientTimestamp = clientTimestamp,
    )

    fun generateMainAccountEntity(
        request: MainAccountCreationRequest = generateMainAccountCreationRequest(),
        timestamp: Instant = TIMESTAMP,
        status: AccountStatus = AccountStatus.ACTIVE,
    ) = MainAccountEntity(
        id = UUID.randomUUID(),
        customerId = request.customerId,
        accountNumber = generateAccountNumber(),
        status = status,
        denomination = request.denomination,
        requestId = request.requestId,
        createdAt = timestamp,
        updatedAt = timestamp,
    )

    fun generateMainAccount(
        id: UUID = UUID.randomUUID(),
        customerId: String = generateCustomerId(),
        accountNumber: String = generateAccountNumber(),
        status: AccountStatus = AccountStatus.ACTIVE,
        denomination: String = "PHP",
        createdAt: Instant = TIMESTAMP,
        updatedAt: Instant = TIMESTAMP,
    ) = MainAccount(
        id = id,
        customerId = customerId,
        accountNumber = accountNumber,
        status = status,
        denomination = denomination,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    fun generateMainAccountCreationRequest(
        requestId: String = generateRequestId(),
        customerId: String = generateCustomerId(),
        denomination: String = "PHP",
        clientTimestamp: Instant = Instant.now(),
        amount: BigDecimal? = BigDecimal("10000"),
    ) = MainAccountCreationRequest(
        requestId = requestId,
        customerId = customerId,
        denomination = denomination,
        clientTimestamp = clientTimestamp,
        amount = amount,
    )

    fun generateTransactionSnapshot(
        id: UUID = UUID.randomUUID(),
        type: TransactionType = TransactionType.CREDIT,
        accountId: UUID = generateMainAccount().id,
        amount: BigDecimal = BigDecimal("10000"),
        operationType: OperationType = OperationType.CREATE_MAIN_ACCOUNT,
        status: TransactionStatus = TransactionStatus.COMPLETED,
        requestId: String = generateRequestId(),
        timestamp: Instant = TIMESTAMP,
    ) = TransactionSnapshot(
        id = id,
        type = type,
        accountId = accountId,
        amount = amount,
        operationType = operationType,
        status = status,
        requestId = requestId,
        timestamp = timestamp,
    )

    fun generateGoalAccountCreationRequest(
        requestId: String = generateRequestId(),
        customerId: String = generateCustomerId(),
        mainAccountId: UUID = UUID.randomUUID(),
        name: String? = null,
        denomination: String = "PHP",
        initialBalance: BigDecimal? = null,
        clientTimestamp: Instant = Instant.now(),
    ) = GoalAccountCreationRequest(
        requestId = requestId,
        customerId = customerId,
        mainAccountId = mainAccountId,
        name = name,
        denomination = denomination,
        initialBalance = initialBalance,
        clientTimestamp = clientTimestamp,
    )

    fun generateDepositRequest(
        requestId: String = generateRequestId(),
        customerId: String = generateCustomerId(),
        accountId: UUID = UUID.randomUUID(),
        amount: BigDecimal = BigDecimal("1000"),
        clientTimestamp: Instant = Instant.now(),
    ) = DepositRequest(
        requestId = requestId,
        customerId = customerId,
        accountId = accountId,
        amount = amount,
        clientTimestamp = clientTimestamp,
    )

    fun generateWithdrawRequest(
        requestId: String = generateRequestId(),
        customerId: String = generateCustomerId(),
        accountId: UUID = UUID.randomUUID(),
        amount: BigDecimal = BigDecimal("1000"),
        clientTimestamp: Instant = Instant.now(),
    ) = WithdrawRequest(
        requestId = requestId,
        customerId = customerId,
        accountId = accountId,
        amount = amount,
        clientTimestamp = clientTimestamp,
    )

    fun generateTransferRequest(
        requestId: String = generateRequestId(),
        customerId: String = generateCustomerId(),
        denomination: String = "PHP",
        sourceAccountId: UUID = UUID.randomUUID(),
        destinationAccountId: UUID = UUID.randomUUID(),
        amount: BigDecimal = BigDecimal("1000"),
        clientTimestamp: Instant = Instant.now(),
    ) = TransferRequest(
        requestId = requestId,
        customerId = customerId,
        denomination = denomination,
        sourceAccountId = sourceAccountId,
        destinationAccountId = destinationAccountId,
        amount = amount,
        clientTimestamp = clientTimestamp,
    )

    private fun generateAccountNumber(): String = AccountNumberGenerator().generate()
}
