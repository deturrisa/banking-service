package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.repository.AccountBalance
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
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
    fun `Given an aggregated balance When the main account balance is requested Then the aggregated balance is returned`() {
        // Given
        val accountId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.sumBalanceByAccountId(accountId)).thenReturn(BigDecimal("8000"))

        // When
        val balance = service.getMainAccountBalance(accountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal("8000"))
    }

    @Test
    fun `Given no aggregated balance When the main account balance is requested Then a zero balance is returned`() {
        // Given
        val accountId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.sumBalanceByAccountId(accountId)).thenReturn(null)

        // When
        val balance = service.getMainAccountBalance(accountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `Given an aggregated balance When the goal account balance is requested Then the aggregated balance is returned`() {
        // Given
        val goalAccountId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.sumBalanceByAccountId(goalAccountId)).thenReturn(BigDecimal("1250"))

        // When
        val balance = service.getGoalAccountBalance(goalAccountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal("1250"))
    }

    @Test
    fun `Given no aggregated balance When the goal account balance is requested Then a zero balance is returned`() {
        // Given
        val goalAccountId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.sumBalanceByAccountId(goalAccountId)).thenReturn(null)

        // When
        val balance = service.getGoalAccountBalance(goalAccountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `Given several goal accounts When their balances are requested together Then a single aggregated query is used`() {
        // Given
        val firstGoalId = UUID.randomUUID()
        val secondGoalId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.sumBalancesByAccountIds(listOf(firstGoalId, secondGoalId)))
            .thenReturn(
                listOf(
                    accountBalance(firstGoalId, BigDecimal("2500")),
                    accountBalance(secondGoalId, BigDecimal("2000")),
                ),
            )

        // When
        val result = service.getGoalAccountBalances(listOf(firstGoalId, secondGoalId))

        // Then
        assertThat(result).hasSize(2)
        assertThat(result[firstGoalId]).isEqualByComparingTo(BigDecimal("2500"))
        assertThat(result[secondGoalId]).isEqualByComparingTo(BigDecimal("2000"))
        verify(transactionSnapshotRepository).sumBalancesByAccountIds(listOf(firstGoalId, secondGoalId))
        verify(transactionSnapshotRepository, never()).sumBalanceByAccountId(any())
    }

    @Test
    fun `Given a goal account absent from the aggregated result When balances are requested Then a zero balance is returned for it`() {
        // Given
        val fundedGoalId = UUID.randomUUID()
        val emptyGoalId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.sumBalancesByAccountIds(listOf(fundedGoalId, emptyGoalId)))
            .thenReturn(listOf(accountBalance(fundedGoalId, BigDecimal("3000"))))

        // When
        val result = service.getGoalAccountBalances(listOf(fundedGoalId, emptyGoalId))

        // Then
        assertThat(result).containsOnlyKeys(fundedGoalId, emptyGoalId)
        assertThat(result[fundedGoalId]).isEqualByComparingTo(BigDecimal("3000"))
        assertThat(result[emptyGoalId]).isEqualByComparingTo(BigDecimal.ZERO)
    }

    @Test
    fun `Given no goal accounts When their balances are requested Then an empty map is returned without querying transaction snapshots`() {
        // When
        val result = service.getGoalAccountBalances(emptyList())

        // Then
        assertThat(result).isEmpty()
        verify(transactionSnapshotRepository, never()).sumBalancesByAccountIds(any())
    }

    private fun accountBalance(
        id: UUID,
        value: BigDecimal,
    ) = object : AccountBalance {
        override val accountId: UUID = id
        override val balance: BigDecimal = value
    }
}
