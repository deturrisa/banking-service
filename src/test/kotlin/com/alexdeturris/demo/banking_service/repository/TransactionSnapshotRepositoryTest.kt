package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.dao.DataIntegrityViolationException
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
                ),
            )
        val withdraw =
            transactionSnapshotRepository.save(
                generateTransactionSnapshot(
                    accountId = accountId,
                    type = TransactionType.DEBIT,
                    operationType = OperationType.WITHDRAW,
                ),
            )

        // When
        val result = transactionSnapshotRepository.findAllByAccountId(accountId)

        // Then
        assertThat(result).hasSize(2)
        assertThat(result.map { it.id }).containsExactlyInAnyOrder(deposit.id, withdraw.id)
    }

    @Test
    fun `Given credits and debits on an account When summing the balance Then credits are added and debits subtracted`() {
        // Given
        val accountId = UUID.randomUUID()
        saveSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("5000"))
        saveSnapshot(accountId = accountId, type = TransactionType.DEBIT, amount = BigDecimal("1500"))
        saveSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("250"))

        // When
        val balance = transactionSnapshotRepository.sumBalanceByAccountId(accountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal("3750"))
    }

    @Test
    fun `Given an account with no snapshots When summing the balance Then no balance is returned`() {
        // When
        val balance = transactionSnapshotRepository.sumBalanceByAccountId(UUID.randomUUID())

        // Then
        assertThat(balance).isNull()
    }

    @Test
    fun `Given snapshots across several accounts When summing balances by account ids Then each account is grouped separately`() {
        // Given
        val firstAccountId = UUID.randomUUID()
        val secondAccountId = UUID.randomUUID()
        saveSnapshot(accountId = firstAccountId, type = TransactionType.CREDIT, amount = BigDecimal("1000"))
        saveSnapshot(accountId = firstAccountId, type = TransactionType.DEBIT, amount = BigDecimal("400"))
        saveSnapshot(accountId = secondAccountId, type = TransactionType.DEBIT, amount = BigDecimal("70"))

        // When
        val balances = transactionSnapshotRepository.sumBalancesByAccountIds(listOf(firstAccountId, secondAccountId))

        // Then
        assertThat(balances).hasSize(2)
        assertThat(balances.associate { it.accountId to it.balance })
            .containsEntry(firstAccountId, BigDecimal("600.00"))
            .containsEntry(secondAccountId, BigDecimal("-70.00"))
    }

    @Test
    fun `Given an account with no snapshots When summing balances by account ids Then that account is absent from the result`() {
        // Given
        val fundedAccountId = UUID.randomUUID()
        val emptyAccountId = UUID.randomUUID()
        saveSnapshot(accountId = fundedAccountId, type = TransactionType.CREDIT, amount = BigDecimal("900"))

        // When
        val balances = transactionSnapshotRepository.sumBalancesByAccountIds(listOf(fundedAccountId, emptyAccountId))

        // Then
        assertThat(balances.map { it.accountId }).containsExactly(fundedAccountId)
    }

    @Test
    fun `Given a negative amount When saving a snapshot Then the constraint rejects the write`() {
        // Given
        val snapshot = generateTransactionSnapshot(amount = BigDecimal("-100"))

        // When
        val thrown = assertThrows<DataIntegrityViolationException> { transactionSnapshotRepository.saveAndFlush(snapshot) }

        // Then
        assertThat(thrown).hasMessageContaining("CK_TRANSACTION_SNAPSHOT_AMOUNT_NON_NEGATIVE")
    }

    @Test
    fun `Given a zero amount When saving a snapshot Then the write is allowed`() {
        // Given
        val snapshot = generateTransactionSnapshot(amount = BigDecimal.ZERO)

        // When
        val saved = transactionSnapshotRepository.saveAndFlush(snapshot)

        // Then
        assertThat(saved.amount).isEqualByComparingTo(BigDecimal.ZERO)
    }

    private fun saveSnapshot(
        accountId: UUID,
        type: TransactionType,
        amount: BigDecimal,
    ) {
        transactionSnapshotRepository.save(
            generateTransactionSnapshot(
                accountId = accountId,
                type = type,
                amount = amount,
                requestId = generateRequestId(),
            ),
        )
    }
}
