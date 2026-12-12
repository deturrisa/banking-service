package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransactionSnapshot
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.util.Optional
import java.util.UUID

@UnitTest
class BalanceServiceTest {
    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val validationService = ValidationService(mock<CustomerRepository>(), mainAccountRepository, mock<GoalAccountRepository>(), mock())

    private val service = BalanceService(transactionSnapshotRepository, validationService)

    @Test
    fun `Given a main account with credit and debit snapshots When balance is requested Then the balance is the sum of credits minus debits`() {
        // Given
        val accountId = UUID.randomUUID()
        whenever(transactionSnapshotRepository.findAllByAccountId(accountId))
            .thenReturn(
                listOf(
                    generateTransactionSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("10000")),
                    generateTransactionSnapshot(accountId = accountId, type = TransactionType.DEBIT, amount = BigDecimal("2500")),
                    generateTransactionSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("500")),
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
        whenever(transactionSnapshotRepository.findAllByAccountId(accountId))
            .thenReturn(listOf(generateTransactionSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("500"))))

        // When
        val balance = service.getMainAccountBalance(accountId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal("500"))
        verify(transactionSnapshotRepository).findAllByAccountId(accountId)
        verify(transactionSnapshotRepository, never()).findAllByAccountId(otherAccountId)
    }

    @Test
    fun `Given a main account owned by the customer When balance with ownership check is requested Then the balance is returned`() {
        // Given
        val customerId = "1234567890"
        val accountId = UUID.randomUUID()
        whenever(mainAccountRepository.findById(accountId))
            .thenReturn(Optional.of(generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))))
        whenever(transactionSnapshotRepository.findAllByAccountId(accountId))
            .thenReturn(listOf(generateTransactionSnapshot(accountId = accountId, type = TransactionType.CREDIT, amount = BigDecimal("10000"))))

        // When
        val balance = service.getMainAccountBalanceWithOwnershipCheck(accountId, customerId)

        // Then
        assertThat(balance).isEqualByComparingTo(BigDecimal("10000"))
    }

    @Test
    fun `Given a main account that does not exist When balance with ownership check is requested Then exception thrown`() {
        // Given
        val accountId = UUID.randomUUID()
        whenever(mainAccountRepository.findById(accountId)).thenReturn(Optional.empty())

        // When
        val thrown =
            assertThrows<RecordDoesNotExistException> {
                service.getMainAccountBalanceWithOwnershipCheck(accountId, "1234567890")
            }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code)
        verify(transactionSnapshotRepository, never()).findAllByAccountId(accountId)
    }

    @Test
    fun `Given a closed main account When balance with ownership check is requested Then exception thrown`() {
        // Given
        val customerId = "1234567890"
        val accountId = UUID.randomUUID()
        whenever(mainAccountRepository.findById(accountId))
            .thenReturn(Optional.of(generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId), status = AccountStatus.CLOSED)))

        // When
        val thrown =
            assertThrows<ValidationException> {
                service.getMainAccountBalanceWithOwnershipCheck(accountId, customerId)
            }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_ACTIVE.code)
        verify(transactionSnapshotRepository, never()).findAllByAccountId(accountId)
    }

    @Test
    fun `Given a main account owned by a different customer When balance with ownership check is requested Then exception thrown`() {
        // Given
        val customerId = "1234567890"
        val accountId = UUID.randomUUID()
        whenever(mainAccountRepository.findById(accountId))
            .thenReturn(Optional.of(generateMainAccountEntity(generateMainAccountCreationRequest(customerId = "0987654321"))))

        // When
        val thrown =
            assertThrows<ValidationException> {
                service.getMainAccountBalanceWithOwnershipCheck(accountId, customerId)
            }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code)
        verify(transactionSnapshotRepository, never()).findAllByAccountId(accountId)
    }
}
