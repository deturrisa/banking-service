package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@UnitTest
class IdempotentExecutorTest {
    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val executor = IdempotentExecutor(transactionSnapshotRepository)

    private val requestId = UUID.randomUUID().toString()

    @Test
    fun `Given a completed result exists for the requestId When executed Then the completed result is returned`() {
        // Given
        val completed = "original-result"

        // When
        val result =
            executor.execute(
                requestId = requestId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                findCompleted = { completed },
                action = { error("action should not run") },
            )

        // Then
        assertThat(result).isEqualTo(completed)
        verify(transactionSnapshotRepository, never()).findByRequestId(any())
    }

    @Test
    fun `Given no completed result no snapshot for the requestId When executed Then run action return result`() {
        // Given
        whenever(transactionSnapshotRepository.findByRequestId(requestId)).thenReturn(null)

        // When
        val result =
            executor.execute(
                requestId = requestId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                findCompleted = { null },
                action = { "fresh-result" },
            )

        // Then
        assertThat(result).isEqualTo("fresh-result")
        verify(transactionSnapshotRepository).findByRequestId(requestId)
    }

    @Test
    fun `Given a snapshot for a different operationType When executed Then exception thrown`() {
        // Given
        whenever(
            transactionSnapshotRepository.findByRequestId(requestId),
        ).thenReturn(generateRandomSnapshot(OperationType.DEPOSIT))

        // When
        val thrown =
            assertThrows<IdempotencyConflictException> {
                executor.execute(
                    requestId = requestId,
                    operationType = OperationType.CREATE_MAIN_ACCOUNT,
                    findCompleted = { null },
                    action = { error("action should not run") },
                )
            }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code)
        assertThat(thrown.message).contains(requestId, OperationType.DEPOSIT.name)
        verify(transactionSnapshotRepository).findByRequestId(requestId)
    }

    @Test
    fun `Given a snapshot for the same operationType but no completed result When executed Then the action runs`() {
        // Given
        whenever(
            transactionSnapshotRepository.findByRequestId(requestId),
        ).thenReturn(generateRandomSnapshot(OperationType.CREATE_MAIN_ACCOUNT))

        // When
        val result =
            executor.execute(
                requestId = requestId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                findCompleted = { null },
                action = { "retry-result" },
            )

        // Then
        assertThat(result).isEqualTo("retry-result")
    }

    private fun generateRandomSnapshot(operationType: OperationType) =
        TransactionSnapshot(
            id = UUID.randomUUID(),
            type = TransactionType.CREDIT,
            accountId = UUID.randomUUID(),
            amount = BigDecimal("10000"),
            operationType = operationType,
            status = TransactionStatus.COMPLETED,
            requestId = requestId,
            timestamp = Instant.parse("2027-01-01T00:00:00Z"),
        )
}
