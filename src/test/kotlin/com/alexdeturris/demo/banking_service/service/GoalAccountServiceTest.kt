package com.alexdeturris.demo.banking_service.service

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

@UnitTest
class GoalAccountServiceTest {
    private val clock: Clock = mock()

    private val repository: GoalAccountRepository = mock()

    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val customerRepository: CustomerRepository = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val idempotentExecutor = IdempotentExecutor(transactionSnapshotRepository)

    private val transactionService = TransactionService(clock, transactionSnapshotRepository, idempotentExecutor)

    private val goalAccountProperties = GoalAccountProperties(limitPerMainAccount = 3)

    private val validationService = ValidationService(customerRepository, mainAccountRepository, repository, goalAccountProperties)

    private val service: GoalAccountService by lazy {
        GoalAccountService(
            clock = clock,
            repository = repository,
            transactionSnapshotRepository = transactionSnapshotRepository,
            idempotentExecutor = idempotentExecutor,
            validationService = validationService,
            transactionService = transactionService,
        )
    }

    private val timestamp = TestFixtures.TIMESTAMP

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(timestamp)
        whenever(transactionSnapshotRepository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<TransactionSnapshot>(0) }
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
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.CREDIT &&
                    snapshot.amount == BigDecimal.ZERO &&
                    snapshot.operationType == OperationType.CREATE_GOAL_ACCOUNT &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.accountId == result.id &&
                    snapshot.requestId == request.requestId &&
                    snapshot.timestamp == timestamp
            },
        )
    }

    @Test
    fun `Given a goal account creation request with an initial balance When request is sent Then a credit snapshot is recorded for the same amount`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("10000.00"))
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
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.CREDIT &&
                    snapshot.amount == BigDecimal("10000.00") &&
                    snapshot.operationType == OperationType.CREATE_GOAL_ACCOUNT &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.accountId == result.id &&
                    snapshot.requestId == request.requestId &&
                    snapshot.timestamp == timestamp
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
            .save(any())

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
        arrangeMainAccount(request)
        val existingGoalEntity = generateGoalAccountEntity(request)
        val existingSnapshot = generateTransactionSnapshot(requestId = requestId, accountId = existingGoalEntity.id)
        whenever(transactionSnapshotRepository.findByRequestId(requestId)).thenReturn(existingSnapshot)
        whenever(repository.findById(existingGoalEntity.id)).thenReturn(Optional.of(existingGoalEntity))

        // When
        val result = service.create(request)

        // Then
        assertThat(result).isEqualTo(GoalAccount.from(existingGoalEntity))
        verify(repository, never()).save(any())
        verify(transactionSnapshotRepository, never()).save(any())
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
        verify(transactionSnapshotRepository, never()).save(any())
    }

    private fun arrangeMainAccount(request: GoalAccountCreationRequest) {
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId))
            .thenReturn(Optional.of(generateMainAccountEntity(generateMainAccountCreationRequest(customerId = request.customerId))))
    }
}
