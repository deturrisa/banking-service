package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.model.TransferResult
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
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
import java.util.UUID

@UnitTest
class TransferServiceTest {
    private val validationService: ValidationService = mock()
    private val transactionService: TransactionService = mock()
    private val idempotentExecutor: IdempotentExecutor = mock()
    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()
    private val mainAccountRepository: MainAccountRepository = mock()
    private val goalAccountRepository: GoalAccountRepository = mock()

    private val service: TransferService by lazy {
        TransferService(
            validationService = validationService,
            transactionService = transactionService,
            idempotentExecutor = idempotentExecutor,
            transactionSnapshotRepository = transactionSnapshotRepository,
            mainAccountRepository = mainAccountRepository,
            goalAccountRepository = goalAccountRepository,
        )
    }

    @BeforeEach
    fun setup() {
        whenever(idempotentExecutor.execute<TransferResult>(any(), any(), any(), any()))
            .thenAnswer { invocation -> invocation.getArgument<() -> TransferResult>(3).invoke() }
    }

    @Test
    fun `Given a valid transfer request When transfer runs Then debit and credit snapshots are posted`() {
        // Given
        val request = generateTransferRequest()
        val result =
            TransferResult(
                debit =
                    generateTransactionSnapshot(
                        type = TransactionType.DEBIT,
                        accountId = request.sourceAccountId,
                        amount = request.amount,
                        operationType = OperationType.TRANSFER,
                        requestId = request.requestId,
                    ),
                credit =
                    generateTransactionSnapshot(
                        type = TransactionType.CREDIT,
                        accountId = request.destinationAccountId,
                        amount = request.amount,
                        operationType = OperationType.TRANSFER,
                        requestId = "${request.requestId}-CREDIT",
                    ),
            )
        whenever(mainAccountRepository.findByIdForUpdate(request.sourceAccountId))
            .thenReturn(mock())
        whenever(mainAccountRepository.findByIdForUpdate(request.destinationAccountId))
            .thenReturn(mock())
        whenever(
            transactionService.postTransferTransactions(
                request.requestId,
                request.sourceAccountId,
                request.destinationAccountId,
                request.amount,
            ),
        ).thenReturn(result)

        // When
        val actual = service.transfer(request)

        // Then
        assertThat(actual).isEqualTo(result)
        verify(validationService).validate(request)
        verify(transactionService).postTransferTransactions(
            request.requestId,
            request.sourceAccountId,
            request.destinationAccountId,
            request.amount,
        )
    }

    @Test
    fun `Given validation fails When transfer runs Then no ledger entry is posted`() {
        // Given
        val request = generateTransferRequest()
        val validationFailure = ValidationException(ErrorCode.INSUFFICIENT_FUNDS.code, "insufficient funds")
        doThrow(validationFailure).whenever(validationService).validate(request)

        // When
        val thrown = assertThrows<ValidationException> { service.transfer(request) }

        // Then
        assertThat(thrown).isSameAs(validationFailure)
        verify(transactionService, never()).postTransferTransactions(any(), any(), any(), any())
    }

    @Test
    fun `Given a repeated requestId for transfer When request is sent Then the original result is returned without posting again`() {
        // Given
        val requestId = generateRequestId()
        val request = generateTransferRequest(requestId = requestId)
        val existing =
            TransferResult(
                debit = generateTransactionSnapshot(requestId = requestId, operationType = OperationType.TRANSFER),
                credit =
                    generateTransactionSnapshot(
                        requestId = "$requestId-CREDIT",
                        operationType = OperationType.TRANSFER,
                    ),
            )
        whenever(idempotentExecutor.execute<TransferResult>(eq(requestId), eq(OperationType.TRANSFER), any(), any()))
            .thenReturn(existing)

        // When
        val result = service.transfer(request)

        // Then
        assertThat(result).isEqualTo(existing)
        verify(validationService, never()).validate(any<TransferRequest>())
        verify(transactionService, never()).postTransferTransactions(any(), any(), any(), any())
    }

    @Test
    fun `Given the idempotent executor reports a conflict When transfer request is sent Then the conflict is surfaced`() {
        // Given
        val requestId = generateRequestId()
        val request = generateTransferRequest(requestId = requestId)
        val conflict = IdempotencyConflictException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code, "conflict")
        whenever(idempotentExecutor.execute<TransferResult>(eq(requestId), eq(OperationType.TRANSFER), any(), any()))
            .thenThrow(conflict)

        // When
        val thrown = assertThrows<IdempotencyConflictException> { service.transfer(request) }

        // Then
        assertThat(thrown).isSameAs(conflict)
        verify(transactionService, never()).postTransferTransactions(any(), any(), any(), any())
    }

    @Test
    fun `Given accounts When transfer locks Then accounts are locked in deterministic id order`() {
        // Given
        val lower = UUID.fromString("00000000-0000-0000-0000-000000000001")
        val higher = UUID.fromString("00000000-0000-0000-0000-000000000002")
        val request =
            generateTransferRequest(
                sourceAccountId = higher,
                destinationAccountId = lower,
            )
        val result =
            TransferResult(
                debit = generateTransactionSnapshot(accountId = higher, type = TransactionType.DEBIT),
                credit = generateTransactionSnapshot(accountId = lower, type = TransactionType.CREDIT),
            )
        whenever(mainAccountRepository.findByIdForUpdate(lower)).thenReturn(mock())
        whenever(mainAccountRepository.findByIdForUpdate(higher)).thenReturn(mock())
        whenever(
            transactionService.postTransferTransactions(
                request.requestId,
                request.sourceAccountId,
                request.destinationAccountId,
                request.amount,
            ),
        ).thenReturn(result)

        // When
        service.transfer(request)

        // Then
        val inOrder = org.mockito.Mockito.inOrder(mainAccountRepository)
        inOrder.verify(mainAccountRepository).findByIdForUpdate(lower)
        inOrder.verify(mainAccountRepository).findByIdForUpdate(higher)
    }
}
