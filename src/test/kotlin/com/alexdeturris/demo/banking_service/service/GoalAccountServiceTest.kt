package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.config.CurrencyProperties
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.doThrow
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.time.Clock
import java.util.Optional

@UnitTest
class GoalAccountServiceTest {
    private val clock: Clock = mock()

    private val repository: GoalAccountRepository = mock()

    private val transactionService: TransactionService = mock()

    private val validationService: ValidationService = mock()

    private val idempotentExecutor: IdempotentExecutor = mock()

    private val balanceService: BalanceService = mock()

    private val currencyProperties =
        CurrencyProperties(
            base = "PHP",
            mainAccountSupported = listOf("PHP"),
            goalAccountSupported = listOf("PHP", "HKD", "USD"),
        )

    private val service: GoalAccountService by lazy {
        GoalAccountService(
            clock = clock,
            repository = repository,
            idempotentExecutor = idempotentExecutor,
            validationService = validationService,
            transactionService = transactionService,
            currencyProperties = currencyProperties,
            balanceService = balanceService,
        )
    }

    private val timestamp = TestFixtures.TIMESTAMP

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(timestamp)
        whenever(idempotentExecutor.execute<GoalAccount>(any(), any(), any(), any()))
            .thenAnswer { invocation -> invocation.getArgument<() -> GoalAccount>(3).invoke() }
    }

    @Test
    fun `Given a valid goal account creation request When request is sent Then goal account is created linked to the parent main account`() {
        // Given
        val request = generateGoalAccountCreationRequest(name = "Disneyland Trip")
        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }

        // When
        val result = service.create(request)

        // Then
        assertThat(result.customerId).isEqualTo(request.customerId)
        assertThat(result.mainAccountId).isEqualTo(request.mainAccountId)
        assertThat(result.name).isEqualTo("Disneyland Trip")
        assertThat(result.status).isEqualTo(AccountStatus.ACTIVE)
        assertThat(result.denomination).isEqualTo("PHP")
        assertThat(result.createdAt).isEqualTo(timestamp)
        assertThat(result.updatedAt).isEqualTo(timestamp)
        verify(repository).save(any())
        verify(validationService).validate(request)
        verify(transactionService).postGoalAccountCreationTransactions(request.requestId, result, request.mainAccountId, request.initialBalance)
    }

    @Test
    fun `Given a goal account creation request with an initial balance When request is sent Then the ledger is posted with the initial balance`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("10000.00"))
        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }

        // When
        val result = service.create(request)

        // Then
        verify(transactionService).postGoalAccountCreationTransactions(request.requestId, result, request.mainAccountId, BigDecimal("10000.00"))
    }

    @Test
    fun `Given the ledger write fails When goal account creation runs Then the goal account creation rolls back entirely`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val ledgerFailure = RuntimeException("Ledger write failed")
        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }
        doThrow(ledgerFailure)
            .whenever(transactionService)
            .postGoalAccountCreationTransactions(eq(request.requestId), any(), eq(request.mainAccountId), anyOrNull())

        // When
        val thrown = assertThrows<RuntimeException> { service.create(request) }

        // Then
        assertThat(thrown).isSameAs(ledgerFailure)
        verify(repository).save(any())
    }

    @Test
    fun `Given validation fails When goal account creation runs Then no account is persisted and no ledger is posted`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val validationFailure = ValidationException(ErrorCode.GOAL_ACCOUNT_LIMIT_REACHED.code, "limit reached")
        doThrow(validationFailure).whenever(validationService).validate(request)

        // When
        val thrown = assertThrows<ValidationException> { service.create(request) }

        // Then
        assertThat(thrown).isSameAs(validationFailure)
        verify(repository, never()).save(any())
        verify(transactionService, never()).postGoalAccountCreationTransactions(any(), any(), any(), anyOrNull())
    }

    @Test
    fun `Given a repeated requestId for goal account creation When request is sent Then the original result is returned`() {
        // Given
        val requestId = generateRequestId()
        val request = generateGoalAccountCreationRequest(requestId = requestId)
        val existingGoalEntity = generateGoalAccountEntity(request)
        whenever(idempotentExecutor.execute<GoalAccount>(eq(requestId), eq(OperationType.CREATE_GOAL_ACCOUNT), any(), any()))
            .thenReturn(GoalAccount.from(existingGoalEntity))

        // When
        val result = service.create(request)

        // Then
        assertThat(result).isEqualTo(GoalAccount.from(existingGoalEntity))
        verify(repository, never()).save(any())
        verify(validationService, never()).validate(any<GoalAccountCreationRequest>())
        verify(transactionService, never()).postGoalAccountCreationTransactions(any(), any(), any(), anyOrNull())
    }

    @Test
    fun `Given the idempotent executor reports a conflict When goal account creation request is sent Then the conflict is surfaced`() {
        // Given
        val requestId = generateRequestId()
        val request = generateGoalAccountCreationRequest(requestId = requestId)
        val conflict = IdempotencyConflictException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code, "conflict")
        whenever(idempotentExecutor.execute<GoalAccount>(eq(requestId), eq(OperationType.CREATE_GOAL_ACCOUNT), any(), any()))
            .thenThrow(conflict)

        // When
        val thrown = assertThrows<IdempotencyConflictException> { service.create(request) }

        // Then
        assertThat(thrown).isSameAs(conflict)
        verify(repository, never()).save(any())
        verify(transactionService, never()).postGoalAccountCreationTransactions(any(), any(), any(), anyOrNull())
    }

    @Test
    fun `Given the parent main account does not exist When goal account creation runs Then a record not found error is surfaced`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val notFound = RecordDoesNotExistException(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code, "missing")
        doThrow(notFound).whenever(validationService).validate(request)

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.create(request) }

        // Then
        assertThat(thrown).isSameAs(notFound)
        verify(repository, never()).save(any())
    }

    @Test
    fun `Given an active goal account with a balance When the goal account is closed Then the balance is swept to the parent main account and the goal account is closed`() {
        // Given
        val balance = BigDecimal("5000")
        val goalAccount = generateGoalAccountEntity()
        val request = generateGoalAccountCloseRequest(goalAccountId = goalAccount.id)
        whenever(repository.findById(goalAccount.id)).thenReturn(Optional.of(goalAccount))
        whenever(balanceService.getGoalAccountBalance(goalAccount.id)).thenReturn(balance)
        whenever(repository.save(any())).thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }

        // When
        val result = service.close(request)

        // Then
        assertThat(result.status).isEqualTo(AccountStatus.CLOSED)
        assertThat(result.updatedAt).isEqualTo(timestamp)
        verify(validationService).validate(request)
        verify(transactionService).postGoalAccountCloseSweepTransactions(request.requestId, goalAccount.id, goalAccount.mainAccountId, balance)
        verify(repository).save(goalAccount)
    }

    @Test
    fun `Given a goal account that is already closed When the goal account is closed Then a validation error is thrown`() {
        TODO("BIG-171: reject closing an already-closed goal account")
    }

    @Test
    fun `Given an active goal account with a zero balance When the goal account is closed Then the goal account is closed and a zero-amount sweep is recorded`() {
        TODO("BIG-171: zero-balance close posts a zero-amount sweep for consistency with creation")
    }

    @Test
    fun `Given the sweep write fails When the goal account is closed Then the status change and sweep snapshots roll back atomically`() {
        TODO("BIG-171: atomicity on failure")
    }
}
