package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.config.CurrencyProperties
import com.alexdeturris.demo.banking_service.config.GoalAccountProperties
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.argThat
import com.nhaarman.mockitokotlin2.doThrow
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
import java.util.UUID

@UnitTest
class GoalAccountServiceTest {
    private val clock: Clock = mock()

    private val repository: GoalAccountRepository = mock()

    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val customerRepository: CustomerRepository = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val idempotentExecutor = IdempotentExecutor(transactionSnapshotRepository)

    private val transactionService = TransactionService(clock, transactionSnapshotRepository)

    private val goalAccountProperties = GoalAccountProperties(limitPerMainAccount = 3)

    private val balanceService = BalanceService(transactionSnapshotRepository)

    private val currencyProperties =
        CurrencyProperties(
            base = "PHP",
            mainAccountSupported = listOf("PHP"),
            goalAccountSupported = listOf("PHP", "HKD", "USD"),
        )

    private val validationService = ValidationService(customerRepository, mainAccountRepository, repository, goalAccountProperties, currencyProperties, balanceService)

    private val service: GoalAccountService by lazy {
        GoalAccountService(
            clock = clock,
            repository = repository,
            transactionSnapshotRepository = transactionSnapshotRepository,
            idempotentExecutor = idempotentExecutor,
            validationService = validationService,
            transactionService = transactionService,
            currencyProperties = currencyProperties,
        )
    }

    private val timestamp = TestFixtures.TIMESTAMP

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(timestamp)
        whenever(transactionSnapshotRepository.saveAll(any<List<TransactionSnapshot>>()))
            .thenAnswer { invocation -> invocation.getArgument<List<TransactionSnapshot>>(0) }
    }

    @Test
    fun `Given a valid goal account creation request When request is sent Then goal account is created linked to the parent main account`() {
        // Given
        val request = generateGoalAccountCreationRequest(name = "Disneyland Trip")
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId))
            .thenReturn(Optional.of(generateMainAccountEntity(generateMainAccountCreationRequest(customerId = request.customerId))))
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
    }

    @Test
    fun `Given a goal account creation request without an initial balance When request is sent Then goal account is created with zero balance`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = null)
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId))
            .thenReturn(Optional.of(generateMainAccountEntity(generateMainAccountCreationRequest(customerId = request.customerId))))
        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }

        // When
        val result = service.create(request)

        // Then
        assertThat(result.status).isEqualTo(AccountStatus.ACTIVE)
        verify(repository).save(any())
        verify(transactionSnapshotRepository).saveAll(
            argThat { snapshots: List<TransactionSnapshot> ->
                snapshots.size == 1 &&
                    snapshots.single().type == TransactionType.CREDIT &&
                    snapshots.single().amount == BigDecimal.ZERO &&
                    snapshots.single().operationType == OperationType.CREATE_GOAL_ACCOUNT &&
                    snapshots.single().status == TransactionStatus.COMPLETED &&
                    snapshots.single().accountId == result.id &&
                    snapshots.single().requestId == request.requestId &&
                    snapshots.single().timestamp == timestamp
            },
        )
    }

    @Test
    fun `Given a goal account creation request with an initial balance When request is sent Then a credit snapshot is recorded for the same amount`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("10000.00"))
        arrangeMainAccount(request)
        arrangeMainAccountBalance(request.mainAccountId, BigDecimal("20000.00"))
        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }

        // When
        val result = service.create(request)

        // Then
        assertThat(result.status).isEqualTo(AccountStatus.ACTIVE)
        verify(repository).save(any())
        verify(transactionSnapshotRepository).saveAll(
            argThat { snapshots: List<TransactionSnapshot> ->
                snapshots.size == 2 &&
                    snapshots.any { it.type == TransactionType.CREDIT && it.amount == BigDecimal("10000.00") && it.accountId == result.id && it.requestId == request.requestId } &&
                    snapshots.any { it.type == TransactionType.DEBIT && it.amount == BigDecimal("10000.00") && it.accountId == request.mainAccountId && it.requestId == "${request.requestId}-DEBIT" }
            },
        )
    }

    @Test
    fun `Given an initial balance When goal account creation succeeds Then the main account is debited and the goal account is credited`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("10000.00"))
        arrangeMainAccount(request)
        arrangeMainAccountBalance(request.mainAccountId, BigDecimal("10000.00"))
        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }

        // When
        val result = service.create(request)

        // Then
        verify(transactionSnapshotRepository).saveAll(
            argThat { snapshots: List<TransactionSnapshot> ->
                snapshots.size == 2 &&
                    snapshots.single { it.type == TransactionType.CREDIT }.run {
                        accountId == result.id &&
                            amount == BigDecimal("10000.00") &&
                            requestId == request.requestId
                    } &&
                    snapshots.single { it.type == TransactionType.DEBIT }.run {
                        accountId == request.mainAccountId &&
                            amount == BigDecimal("10000.00") &&
                            requestId == "${request.requestId}-DEBIT"
                    }
            },
        )
    }

    @Test
    fun `Given the snapshot write fails When goal account creation runs Then the goal account creation rolls back entirely`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        arrangeMainAccount(request)
        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<GoalAccountEntity>(0) }
        val snapshotFailure = RuntimeException("Snapshot write failed")
        doThrow(snapshotFailure)
            .whenever(transactionSnapshotRepository)
            .saveAll(any<List<TransactionSnapshot>>())

        // When
        val thrown = assertThrows<RuntimeException> { service.create(request) }

        // Then
        assertThat(thrown).isSameAs(snapshotFailure)
        verify(repository).save(any())
    }

    @Test
    fun `Given a repeated requestId for goal account creation When request is sent Then the original result is returned`() {
        // Given
        val requestId = generateRequestId()
        val request = generateGoalAccountCreationRequest(requestId = requestId)
        val existingGoalEntity = generateGoalAccountEntity(request)
        whenever(repository.findByRequestId(requestId)).thenReturn(existingGoalEntity)

        // When
        val result = service.create(request)

        // Then
        assertThat(result).isEqualTo(GoalAccount.from(existingGoalEntity))
        verify(repository, never()).save(any())
        verify(transactionSnapshotRepository, never()).saveAll(any<List<TransactionSnapshot>>())
    }

    @Test
    fun `Given a requestId used for a different operation When goal account creation request is sent Then idempotency conflict is thrown`() {
        // Given
        val requestId = generateRequestId()
        val request = generateGoalAccountCreationRequest(requestId = requestId)
        arrangeMainAccount(request)
        val existingSnapshot = generateTransactionSnapshot(requestId = requestId, operationType = OperationType.DEPOSIT)
        whenever(transactionSnapshotRepository.findByRequestId(requestId)).thenReturn(existingSnapshot)

        // When
        val thrown = assertThrows<IdempotencyConflictException> { service.create(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code)
        assertThat(thrown.message).contains(requestId, OperationType.DEPOSIT.name)
        verify(repository, never()).save(any())
        verify(transactionSnapshotRepository, never()).saveAll(any<List<TransactionSnapshot>>())
    }

    private fun arrangeMainAccount(request: GoalAccountCreationRequest) {
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId))
            .thenReturn(Optional.of(generateMainAccountEntity(generateMainAccountCreationRequest(customerId = request.customerId))))
    }

    private fun arrangeMainAccountBalance(
        mainAccountId: UUID,
        balance: BigDecimal,
    ) {
        whenever(transactionSnapshotRepository.findAllByAccountId(mainAccountId))
            .thenReturn(listOf(generateTransactionSnapshot(accountId = mainAccountId, type = TransactionType.CREDIT, amount = balance)))
    }
}
