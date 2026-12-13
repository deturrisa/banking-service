package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransferRequest
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.doThrow
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.whenever
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import java.time.Clock

@UnitTest
class TransferServiceTest {
    private val clock: Clock = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val goalAccountRepository: GoalAccountRepository = mock()

    private val validationService: ValidationService = mock()

    private val transactionService: TransactionService = mock()

    private val idempotentExecutor: IdempotentExecutor = mock()

    private val service: TransferService by lazy {
        TransferService(
            clock = clock,
            mainAccountRepository = mainAccountRepository,
            goalAccountRepository = goalAccountRepository,
            validationService = validationService,
            transactionService = transactionService,
            idempotentExecutor = idempotentExecutor,
        )
    }

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(TIMESTAMP)
        whenever(idempotentExecutor.execute<TransactionSnapshot>(any(), any(), any(), any()))
            .thenAnswer { invocation -> invocation.getArgument<() -> TransactionSnapshot>(3).invoke() }
    }

    @Test
    fun `Given a valid transfer request When transfer is executed Then both ledger legs are posted`() {
        // Given
        val request = generateTransferRequest()

        // When
        service.transfer(request)

        // Then
        TODO("BIG-170: assert the DEBIT leg on the source and CREDIT leg on the destination are posted in one saveAll")
    }

    @Test
    fun `Given a completed transfer with the same requestId When transfer is executed Then the original result is returned without posting new legs`() {
        // Given
        val request = generateTransferRequest()
        val existingSnapshot = generateTransactionSnapshot(operationType = OperationType.TRANSFER, requestId = request.requestId)
        whenever(idempotentExecutor.execute<TransactionSnapshot>(eq(request.requestId), eq(OperationType.TRANSFER), any(), any()))
            .thenReturn(existingSnapshot)

        // When
        val result = service.transfer(request)

        // Then
        TODO("BIG-170: assert the idempotent replay returns the original snapshot and posts no new legs")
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
        TODO("BIG-170: assert the conflict error code is surfaced")
    }

    @Test
    fun `Given an invalid transfer request When transfer is executed Then a validation error is thrown`() {
        // Given
        val request = generateTransferRequest()
        doThrow(ValidationException(ErrorCode.INVALID_FIELD.code, "invalid transfer")).whenever(validationService).validate(request)

        // When
        val thrown = assertThrows<ValidationException> { service.transfer(request) }

        // Then
        TODO("BIG-170: assert validation runs inside the idempotent action block")
    }
}
