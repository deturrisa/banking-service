package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.util.UUID

@UnitTest
class BalanceServiceTest {
    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val service = BalanceService(transactionSnapshotRepository)

    @Test
    fun `Given a main account with credit and debit snapshots When balance is requested Then the balance is the sum of credits minus debits`() {
        // Given
        val accountId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.findAllByAccountId(accountId))
            .thenReturn(
                listOf(
                    generateTransactionSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("10000"), requestId = generateRequestId()),
                    generateTransactionSnapshot(accountId = accountId, type = TransactionType.DEBIT, amount = BigDecimal("2500"), requestId = generateRequestId()),
                    generateTransactionSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("500"), requestId = generateRequestId()),
                ),
            )

        // When
        val balance = service.getMainAccountBalance(accountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal("8000"))
    }

    @Test
    fun `Given a main account with no transaction history When balance is requested Then the balance is zero`() {
        // Given
        val accountId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.findAllByAccountId(accountId)).thenReturn(emptyList())

        // When
        val balance = service.getMainAccountBalance(accountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `Given snapshots belonging to other accounts When balance is requested Then only the account's own history is summed`() {
        // Given
        val accountId = UUID.randomUUID()
        val otherAccountId = UUID.randomUUID()
        val snapshot = generateTransactionSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("500"))
        whenever(transactionSnapshotRepository.findAllByAccountId(accountId))
            .thenReturn(listOf(snapshot))

        // When
        val balance = service.getMainAccountBalance(accountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal("500"))
        verify(transactionSnapshotRepository).findAllByAccountId(accountId)
        verify(transactionSnapshotRepository, never()).findAllByAccountId(otherAccountId)
    }

    @Test
    fun `Given several goal accounts When their balances are requested together Then each balance is derived from its own snapshots in a single query`() {
        // Given
        val firstGoalId = UUID.randomUUID()
        val secondGoalId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.findAllByAccountIdIn(listOf(firstGoalId, secondGoalId)))
            .thenReturn(
                listOf(
                    generateTransactionSnapshot(accountId = firstGoalId, type = TransactionType.CREDIT, amount = BigDecimal("3000"), requestId = generateRequestId()),
                    generateTransactionSnapshot(accountId = firstGoalId, type = TransactionType.DEBIT, amount = BigDecimal("500"), requestId = generateRequestId()),
                    generateTransactionSnapshot(accountId = secondGoalId, type = TransactionType.CREDIT, amount = BigDecimal("2000"), requestId = generateRequestId()),
                ),
            )

        // When
        val result = service.getGoalAccountBalances(listOf(firstGoalId, secondGoalId))

        // Then
        assertThat(result).hasSize(2)
        assertThat(result[firstGoalId]).isEqualByComparingTo(BigDecimal("2500"))
        assertThat(result[secondGoalId]).isEqualByComparingTo(BigDecimal("2000"))
        verify(transactionSnapshotRepository).findAllByAccountIdIn(listOf(firstGoalId, secondGoalId))
        verify(transactionSnapshotRepository, never()).findAllByAccountId(any())
    }

    @Test
    fun `Given a goal account with no transaction history When its balance is requested Then a zero balance is returned`() {
        // Given
        val fundedGoalId = UUID.randomUUID()
        val emptyGoalId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.findAllByAccountIdIn(listOf(fundedGoalId, emptyGoalId)))
            .thenReturn(listOf(generateTransactionSnapshot(accountId = fundedGoalId, type = TransactionType.CREDIT, amount = BigDecimal("3000"), requestId = generateRequestId())))

        // When
        val result = service.getGoalAccountBalances(listOf(fundedGoalId, emptyGoalId))

        // Then
        assertThat(result[emptyGoalId]).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `Given no goal accounts When their balances are requested Then an empty map is returned without querying transaction snapshots`() {
        // When
        val result = service.getGoalAccountBalances(emptyList())

        // Then
        assertThat(result).isEmpty()
        verify(transactionSnapshotRepository, never()).findAllByAccountIdIn(any())
    }
}
