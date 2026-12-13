package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.AccountTypeResolver
import com.alexdeturris.demo.banking_service.component.IdempotentExecutor
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransferRequest
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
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

@UnitTest
class TransferServiceTest {
    private val clock: Clock = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val goalAccountRepository: GoalAccountRepository = mock()

    private val validationService: ValidationService = mock()

    private val transactionService: TransactionService = mock()

    private val idempotentExecutor: IdempotentExecutor = mock()

    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val accountTypeResolver: AccountTypeResolver = mock()

    private val service: TransferService by lazy {
        TransferService(
            validationService = validationService,
            transactionService = transactionService,
            idempotentExecutor = idempotentExecutor,
            transactionSnapshotRepository = transactionSnapshotRepository,
            accountTypeResolver = accountTypeResolver,
        )
    }

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(TIMESTAMP)
        whenever(idempotentExecutor.execute<TransactionSnapshot>(any(), any(), any(), any()))
            .thenAnswer { invocation -> invocation.getArgument<() -> TransactionSnapshot>(3).invoke() }
    }

    @Test
    fun `Given a valid transfer request When transfer is executed Then both transaction snapshots are posted`() {
        // Given
        val request = generateTransferRequest(amount = BigDecimal("1000"))
        val sourceSnapshot = generateTransactionSnapshot(operationType = OperationType.TRANSFER, requestId = request.requestId)
        whenever(transactionService.postTransferTransactions(request.requestId, request.sourceAccountId, request.destinationAccountId, request.amount))
            .thenReturn(sourceSnapshot)

        // When
        val result = service.transfer(request)

        // Then
        assertThat(result).isEqualTo(sourceSnapshot)
        verify(validationService).validate(request)
        verify(transactionService).postTransferTransactions(request.requestId, request.sourceAccountId, request.destinationAccountId, request.amount)
    }

    @Test
    fun `Given a completed transfer with the same requestId When transfer is executed Then the original result is returned without posting new transaction snapshots`() {
        // Given
        val request = generateTransferRequest()
        val existingSnapshot = generateTransactionSnapshot(operationType = OperationType.TRANSFER, requestId = request.requestId)
        whenever(idempotentExecutor.execute<TransactionSnapshot>(eq(request.requestId), eq(OperationType.TRANSFER), any(), any()))
            .thenReturn(existingSnapshot)

        // When
        val result = service.transfer(request)

        // Then
        assertThat(result).isSameAs(existingSnapshot)
        verify(transactionService, never()).postTransferTransactions(any(), any(), any(), any())
    }

    @Test
    fun `Given a requestId already used by another operation When transfer is executed Then an idempotency conflict is thrown`() {
        // Given
        val request = generateTransferRequest()
        val conflict = IdempotencyConflictException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code, "conflict")
        whenever(idempotentExecutor.execute<TransactionSnapshot>(eq(request.requestId), eq(OperationType.TRANSFER), any(), any()))
            .thenThrow(conflict)

        // When
        val thrown = assertThrows<IdempotencyConflictException> { service.transfer(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code)
        verify(transactionService, never()).postTransferTransactions(any(), any(), any(), any())
    }

    @Test
    fun `Given an invalid transfer request When transfer is executed Then a validation error is thrown`() {
        // Given
        val request = generateTransferRequest()
        doThrow(ValidationException(ErrorCode.INVALID_FIELD.code, "invalid transfer")).whenever(validationService).validate(request)

        // When
        val thrown = assertThrows<ValidationException> { service.transfer(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
        verify(transactionService, never()).postTransferTransactions(any(), any(), any(), any())
    }
}
