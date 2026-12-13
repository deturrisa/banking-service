package com.alexdeturris.demo.banking_service.component

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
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
        verify(transactionSnapshotRepository, never()).findAllByRequestId(any())
    }

    @Test
    fun `Given no completed result no snapshot for the requestId When executed Then run action return result`() {
        // Given
        whenever(transactionSnapshotRepository.findAllByRequestId(requestId)).thenReturn(emptyList())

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
        verify(transactionSnapshotRepository).findAllByRequestId(requestId)
    }

    @Test
    fun `Given a snapshot for a different operationType When executed Then exception thrown`() {
        // Given
        val snapshot = generateTransactionSnapshot(requestId = requestId, operationType = OperationType.DEPOSIT)
        whenever(
            transactionSnapshotRepository.findAllByRequestId(requestId),
        ).thenReturn(listOf(snapshot))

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
        verify(transactionSnapshotRepository).findAllByRequestId(requestId)
    }

    @Test
    fun `Given a snapshot for the same operationType but no completed result When executed Then the action runs`() {
        // Given
        val snapshot = generateTransactionSnapshot(requestId = requestId, operationType = OperationType.CREATE_MAIN_ACCOUNT)
        whenever(
            transactionSnapshotRepository.findAllByRequestId(requestId),
        ).thenReturn(listOf(snapshot))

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
}
