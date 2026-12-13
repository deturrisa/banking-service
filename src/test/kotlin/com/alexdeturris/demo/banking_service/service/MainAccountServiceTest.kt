package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.DepositRequest
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateDepositRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateWithdrawRequest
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val GENERATED_ACCOUNT_NUMBER = "4539578763621486"

@UnitTest
class MainAccountServiceTest {
    private val clock: Clock = mock()

    private val repository: MainAccountRepository = mock()

    private val transactionService: TransactionService = mock()

    private val validationService: ValidationService = mock()

    private val idempotentExecutor: IdempotentExecutor = mock()

    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val accountNumberGenerator: AccountNumberGenerator = mock()

    private val service: MainAccountService by lazy {
        MainAccountService(
            clock = clock,
            repository = repository,
            transactionService = transactionService,
            validationService = validationService,
            idempotentExecutor = idempotentExecutor,
            transactionSnapshotRepository = transactionSnapshotRepository,
            accountNumberGenerator = accountNumberGenerator,
        )
    }

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(TIMESTAMP)
        whenever(accountNumberGenerator.generate()).thenReturn(GENERATED_ACCOUNT_NUMBER)
        whenever(idempotentExecutor.execute<MainAccount>(any(), any(), any(), any()))
            .thenAnswer { invocation -> invocation.getArgument<() -> MainAccount>(3).invoke() }
    }

    @Test
    fun `Given a valid account creation request with no amount When request is sent Then account is created`() {
        // Given
        val customerId = generateCustomerId()
        val requestId = generateRequestId()
        val request = generateMainAccountCreationRequest(requestId = requestId, customerId = customerId, amount = null)

        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<MainAccountEntity>(0) }

        // When
        service.create(request).run {
            // Then
            assertTrue(id.toString().isNotEmpty())
            assertThat(accountNumber).isEqualTo(GENERATED_ACCOUNT_NUMBER)
            assertThat(status).isEqualTo(AccountStatus.ACTIVE)
            assertEquals(customerId, customerId)
            assertEquals(AccountStatus.ACTIVE, status)
            assertEquals("PHP", denomination)

            verify(transactionService).postMainAccountCreationTransaction(requestId, this, null)
        }
    }

    @Test
    fun `Given a valid account creation request with an amount When request is sent Then account is created`() {
        // Given
        val customerId = generateCustomerId()
        val requestId = generateRequestId()
        val request = generateMainAccountCreationRequest(requestId = requestId, customerId = customerId)

        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<MainAccountEntity>(0) }

        // When
        service.create(request).run {
            // Then
            assertTrue(id.toString().isNotEmpty())
            assertThat(accountNumber).isEqualTo(GENERATED_ACCOUNT_NUMBER)
            assertThat(status).isEqualTo(AccountStatus.ACTIVE)
            assertEquals(customerId, customerId)
            assertEquals(AccountStatus.ACTIVE, status)
            assertEquals("PHP", denomination)

            verify(transactionService).postMainAccountCreationTransaction(requestId, this, BigDecimal("10000"))
        }
    }

    @Test
    fun `Given a repeated requestId for account creation When request is sent Then the original result is returned`() {
        // Given
        val requestId = generateRequestId()
        val request = generateMainAccountCreationRequest(requestId = requestId)
        val existingEntity = generateMainAccountEntity(request)
        whenever(idempotentExecutor.execute<MainAccount>(eq(requestId), eq(OperationType.CREATE_MAIN_ACCOUNT), any(), any()))
            .thenReturn(MainAccount.from(existingEntity))

        // When
        val result = service.create(request)

        // Then
        assertThat(result).isEqualTo(MainAccount.from(existingEntity))
        verify(repository, never()).save(any())
        verify(transactionService, never()).postMainAccountCreationTransaction(any(), any(), anyOrNull())
    }

    @Test
    fun `Given the idempotent executor reports a conflict When request is sent Then the conflict is surfaced`() {
        // Given
        val requestId = generateRequestId()
        val request = generateMainAccountCreationRequest(requestId = requestId)
        val conflict = IdempotencyConflictException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code, "conflict")
        whenever(idempotentExecutor.execute<MainAccount>(eq(requestId), eq(OperationType.CREATE_MAIN_ACCOUNT), any(), any()))
            .thenThrow(conflict)

        // When
        val thrown = assertThrows<IdempotencyConflictException> { service.create(request) }

        // Then
        assertThat(thrown).isSameAs(conflict)
        verify(repository, never()).save(any())
        verify(transactionService, never()).postMainAccountCreationTransaction(any(), any(), anyOrNull())
    }

    @Test
    fun `Given a valid deposit request When deposit runs Then a credit snapshot is posted to the main account and returned`() {
        // Given
        val request = generateDepositRequest()
        val snapshot =
            generateTransactionSnapshot(
                accountId = request.accountId,
                amount = request.amount,
                operationType = OperationType.DEPOSIT,
                requestId = request.requestId,
            )
        whenever(transactionService.postDepositTransaction(request.requestId, request.accountId, request.amount))
            .thenReturn(snapshot)

        // When
        val result = service.deposit(request)

        // Then
        assertThat(result).isEqualTo(snapshot)
        verify(validationService).validate(request)
        verify(transactionService).postDepositTransaction(request.requestId, request.accountId, request.amount)
    }

    @Test
    fun `Given validation fails When deposit runs Then no ledger entry is posted`() {
        // Given
        val request = generateDepositRequest()
        val validationFailure = ValidationException(ErrorCode.INVALID_FIELD.code, "invalid amount")
        doThrow(validationFailure).whenever(validationService).validate(request)

        // When
        val thrown = assertThrows<ValidationException> { service.deposit(request) }

        // Then
        assertThat(thrown).isSameAs(validationFailure)
        verify(transactionService, never()).postDepositTransaction(any(), any(), any())
    }

    @Test
    fun `Given a repeated requestId for deposit When request is sent Then the original snapshot is returned without posting again`() {
        // Given
        val requestId = generateRequestId()
        val request = generateDepositRequest(requestId = requestId)
        val existingSnapshot =
            generateTransactionSnapshot(
                requestId = requestId,
                operationType = OperationType.DEPOSIT,
            )
        whenever(idempotentExecutor.execute<TransactionSnapshot>(eq(requestId), eq(OperationType.DEPOSIT), any(), any()))
            .thenReturn(existingSnapshot)

        // When
        val result = service.deposit(request)

        // Then
        assertThat(result).isEqualTo(existingSnapshot)
        verify(validationService, never()).validate(any<DepositRequest>())
        verify(transactionService, never()).postDepositTransaction(any(), any(), any())
    }

    @Test
    fun `Given a deposit snapshot exists for the requestId When deposit runs Then the lookup is scoped to deposits and the original snapshot is returned`() {
        // Given
        val requestId = generateRequestId()
        val request = generateDepositRequest(requestId = requestId)
        val existingSnapshot = generateTransactionSnapshot(requestId = requestId, operationType = OperationType.DEPOSIT)
        whenever(transactionSnapshotRepository.findByRequestIdAndOperationType(requestId, OperationType.DEPOSIT))
            .thenReturn(existingSnapshot)
        whenever(idempotentExecutor.execute<TransactionSnapshot>(any(), any(), any(), any()))
            .thenAnswer { invocation ->
                invocation.getArgument<() -> TransactionSnapshot?>(2).invoke()
                    ?: invocation.getArgument<() -> TransactionSnapshot>(3).invoke()
            }

        // When
        val result = service.deposit(request)

        // Then
        assertThat(result).isEqualTo(existingSnapshot)
        verify(transactionSnapshotRepository).findByRequestIdAndOperationType(requestId, OperationType.DEPOSIT)
        verify(validationService, never()).validate(any<DepositRequest>())
        verify(transactionService, never()).postDepositTransaction(any(), any(), any())
    }

    @Test
    fun `Given the idempotent executor reports a conflict When deposit request is sent Then the conflict is surfaced`() {
        // Given
        val requestId = generateRequestId()
        val request = generateDepositRequest(requestId = requestId)
        val conflict = IdempotencyConflictException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code, "conflict")
        whenever(idempotentExecutor.execute<TransactionSnapshot>(eq(requestId), eq(OperationType.DEPOSIT), any(), any()))
            .thenThrow(conflict)

        // When
        val thrown = assertThrows<IdempotencyConflictException> { service.deposit(request) }

        // Then
        assertThat(thrown).isSameAs(conflict)
        verify(transactionService, never()).postDepositTransaction(any(), any(), any())
    }

    @Test
    fun `Given a valid withdraw request When withdraw runs Then a debit snapshot is posted to the main account and returned`() {
        // Given
        val request = generateWithdrawRequest()
        val snapshot =
            generateTransactionSnapshot(
                accountId = request.accountId,
                type = TransactionType.DEBIT,
                amount = request.amount,
                operationType = OperationType.WITHDRAW,
                requestId = request.requestId,
            )
        whenever(transactionService.postWithdrawTransaction(request.requestId, request.accountId, request.amount))
            .thenReturn(snapshot)

        // When
        val result = service.withdraw(request)

        // Then
        assertThat(result).isEqualTo(snapshot)
        verify(validationService).validate(request)
        verify(transactionService).postWithdrawTransaction(request.requestId, request.accountId, request.amount)
    }

    @Test
    fun `Given validation fails When withdraw runs Then no ledger entry is posted`() {
        // Given
        val request = generateWithdrawRequest()
        val validationFailure = ValidationException(ErrorCode.INSUFFICIENT_FUNDS.code, "insufficient funds")
        doThrow(validationFailure).whenever(validationService).validate(request)

        // When
        val thrown = assertThrows<ValidationException> { service.withdraw(request) }

        // Then
        assertThat(thrown).isSameAs(validationFailure)
        verify(transactionService, never()).postWithdrawTransaction(any(), any(), any())
    }
}
