package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import java.math.BigDecimal
import java.util.UUID

@DataJpaTest
class TransactionSnapshotRepositoryTest {
    @Autowired
    private lateinit var transactionSnapshotRepository: TransactionSnapshotRepository

    @Test
    fun `Given a persisted snapshot When finding all by request id Then the snapshot is returned`() {
        // Given
        val requestId = generateRequestId()
        transactionSnapshotRepository.save(
            generateTransactionSnapshot(requestId = requestId, type = TransactionType.CREDIT),
        )

        // When
        val results = transactionSnapshotRepository.findAllByRequestId(requestId)

        // Then
        assertThat(results).hasSize(1)
        assertThat(results.single().requestId).isEqualTo(requestId)
        assertThat(results.single().type).isEqualTo(TransactionType.CREDIT)
    }

    @Test
    fun `Given a persisted snapshot When finding all by request id and operation type Then the matching snapshot is returned`() {
        // Given
        val requestId = generateRequestId()
        transactionSnapshotRepository.save(
            generateTransactionSnapshot(
                requestId = requestId,
                operationType = OperationType.WITHDRAW,
                type = TransactionType.DEBIT,
                amount = BigDecimal("2500"),
            ),
        )

        // When
        val results =
            transactionSnapshotRepository.findAllByRequestIdAndOperationType(
                requestId = requestId,
                operationType = OperationType.WITHDRAW,
            )

        // Then
        assertThat(results).hasSize(1)
        assertThat(results.single().requestId).isEqualTo(requestId)
        assertThat(results.single().operationType).isEqualTo(OperationType.WITHDRAW)
    }

    @Test
    fun `Given multiple snapshots for an account When finding all by account id Then all snapshots are returned`() {
        // Given
        val accountId = UUID.randomUUID()
        val deposit =
            transactionSnapshotRepository.save(
                generateTransactionSnapshot(
                    accountId = accountId,
                    type = TransactionType.CREDIT,
                    operationType = OperationType.DEPOSIT,
                    status = TransactionStatus.COMPLETED,
                ),
            )
        val withdraw =
            transactionSnapshotRepository.save(
                generateTransactionSnapshot(
                    accountId = accountId,
                    type = TransactionType.DEBIT,
                    operationType = OperationType.WITHDRAW,
                    status = TransactionStatus.COMPLETED,
                ),
            )

        // When
        val result = transactionSnapshotRepository.findAllByAccountId(accountId)

        // Then
        assertThat(result).hasSize(2)
        assertThat(result.map { it.id }).containsExactlyInAnyOrder(deposit.id, withdraw.id)
    }

    @Test
    fun `Given snapshots across several accounts When finding all by account ids Then only the requested accounts snapshots are returned`() {
        // Given
        val firstAccountId = UUID.randomUUID()
        val secondAccountId = UUID.randomUUID()
        val otherAccountId = UUID.randomUUID()
        transactionSnapshotRepository.save(
            generateTransactionSnapshot(accountId = firstAccountId, requestId = generateRequestId()),
        )
        transactionSnapshotRepository.save(
            generateTransactionSnapshot(accountId = secondAccountId, requestId = generateRequestId()),
        )
        transactionSnapshotRepository.save(
            generateTransactionSnapshot(accountId = otherAccountId, requestId = generateRequestId()),
        )

        // When
        val result = transactionSnapshotRepository.findAllByAccountIdIn(listOf(firstAccountId, secondAccountId))

        // Then
        assertThat(result).hasSize(2)
        assertThat(result.map { it.accountId }).containsExactlyInAnyOrder(firstAccountId, secondAccountId)
    }
}
