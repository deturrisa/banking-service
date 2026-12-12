package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.UnitTest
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
}
