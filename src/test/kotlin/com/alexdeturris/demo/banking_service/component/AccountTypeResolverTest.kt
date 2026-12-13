package com.alexdeturris.demo.banking_service.component

import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.model.ResolvedAccount
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountEntity
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import java.util.Optional

@UnitTest
class AccountTypeResolverTest {
    private val mainAccountRepository: MainAccountRepository = mock()

    private val goalAccountRepository: GoalAccountRepository = mock()

    private val resolver = AccountTypeResolver(mainAccountRepository, goalAccountRepository)

    @Test
    fun `Given an account id that belongs to a main account When the account is resolved Then the main account is returned`() {
        // Given
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = generateCustomerId()))
        whenever(mainAccountRepository.findById(mainAccount.id)).thenReturn(Optional.of(mainAccount))

        // When
        val result = resolver.resolve(mainAccount.id)

        // Then
        assertThat(result).isEqualTo(ResolvedAccount.Main(mainAccount))
    }

    @Test
    fun `Given an account id that belongs to a goal account When the account is resolved Then the goal account is returned`() {
        // Given
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = generateCustomerId()))
        val goalAccount = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = mainAccount.customerId, mainAccountId = mainAccount.id))
        whenever(mainAccountRepository.findById(goalAccount.id)).thenReturn(Optional.empty())
        whenever(goalAccountRepository.findById(goalAccount.id)).thenReturn(Optional.of(goalAccount))

        // When
        val result = resolver.resolve(goalAccount.id)

        // Then
        assertThat(result).isEqualTo(ResolvedAccount.Goal(goalAccount))
    }

    @Test
    fun `Given an account id that exists in neither repository When the account is resolved Then null is returned`() {
        // Given
        val accountId = generateMainAccountEntity(generateMainAccountCreationRequest()).id
        whenever(mainAccountRepository.findById(accountId)).thenReturn(Optional.empty())
        whenever(goalAccountRepository.findById(accountId)).thenReturn(Optional.empty())

        // When
        val result = resolver.resolve(accountId)

        // Then
        assertThat(result).isNull()
    }

    @Test
    fun `Given a main account When the account is locked Then the main account row is pessimistically locked`() {
        // Given
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = generateCustomerId()))
        whenever(mainAccountRepository.findById(mainAccount.id)).thenReturn(Optional.of(mainAccount))

        // When
        resolver.lock(mainAccount.id)

        // Then
        verify(mainAccountRepository).lockById(mainAccount.id)
        verify(goalAccountRepository, never()).lockById(any())
    }

    @Test
    fun `Given a goal account When the account is locked Then the goal account row is pessimistically locked`() {
        // Given
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = generateCustomerId()))
        val goalAccount = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = mainAccount.customerId, mainAccountId = mainAccount.id))
        whenever(mainAccountRepository.findById(goalAccount.id)).thenReturn(Optional.empty())
        whenever(goalAccountRepository.findById(goalAccount.id)).thenReturn(Optional.of(goalAccount))

        // When
        resolver.lock(goalAccount.id)

        // Then
        verify(goalAccountRepository).lockById(goalAccount.id)
        verify(mainAccountRepository, never()).lockById(any())
    }

    @Test
    fun `Given an account id that exists in neither repository When the account is locked Then an account not found error is thrown`() {
        // Given
        val accountId = generateMainAccountEntity(generateMainAccountCreationRequest()).id
        whenever(mainAccountRepository.findById(accountId)).thenReturn(Optional.empty())
        whenever(goalAccountRepository.findById(accountId)).thenReturn(Optional.empty())

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { resolver.lock(accountId) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.ACCOUNT_NOT_FOUND.code)
        verify(mainAccountRepository, never()).lockById(any())
        verify(goalAccountRepository, never()).lockById(any())
    }
}
