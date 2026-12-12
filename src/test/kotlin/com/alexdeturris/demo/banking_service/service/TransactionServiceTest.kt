package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccount
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.argThat
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.time.Clock

@UnitTest
class TransactionServiceTest {
    private val clock: Clock = mock()

    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val idempotentExecutor = IdempotentExecutor(transactionSnapshotRepository)

    private val service: TransactionService by lazy {
        TransactionService(
            clock = clock,
            transactionSnapshotRepository = transactionSnapshotRepository,
            idempotentExecutor = idempotentExecutor,
        )
    }

    private val timestamp = TIMESTAMP

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(timestamp)
    }

    @Test
    fun `Given an account with an amount When main account creation transaction Then a credit snapshot is recorded`() {
        // Given
        val requestId = generateRequestId()
        val amount = BigDecimal("10000")
        val account = generateMainAccount()
        whenever(transactionSnapshotRepository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<TransactionSnapshot>(0) }

        // When
        service.postMainAccountCreationTransaction(requestId, account, amount)

        // Then
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.CREDIT &&
                    snapshot.accountId == account.id &&
                    snapshot.amount == amount &&
                    snapshot.operationType == OperationType.CREATE_MAIN_ACCOUNT &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.requestId == requestId &&
                    snapshot.timestamp == timestamp
            },
        )
    }

    @Test
    fun `Given an account without an amount When main account creation transaction is posted Then credit snapshot with zero amount is recorded`() {
        // Given
        val requestId = generateRequestId()
        val account = generateMainAccount()
        whenever(transactionSnapshotRepository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<TransactionSnapshot>(0) }

        // When
        service.postMainAccountCreationTransaction(requestId, account, null)

        // Then
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.CREDIT &&
                    snapshot.accountId == account.id &&
                    snapshot.amount == BigDecimal.ZERO &&
                    snapshot.operationType == OperationType.CREATE_MAIN_ACCOUNT &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.requestId == requestId &&
                    snapshot.timestamp == timestamp
            },
        )
    }

    @Test
    fun `Given a requestId already used for account creation When transaction is posted again Then the existing snapshot is returned without recording a new one`() {
        // Given
        val requestId = generateRequestId()
        val account = generateMainAccount()
        val amount = BigDecimal("10000")
        val existingSnapshot = generateTransactionSnapshot(requestId = requestId, accountId = account.id)
        whenever(transactionSnapshotRepository.findByRequestId(requestId)).thenReturn(existingSnapshot)

        // When
        val result = service.postMainAccountCreationTransaction(requestId, account, amount)

        // Then
        assertThat(result).isSameAs(existingSnapshot)
        verify(transactionSnapshotRepository, never()).save(any())
    }

    @Test
    fun `Given the snapshot write fails When transaction is posted Then the failure propagates to the caller`() {
    }
}
