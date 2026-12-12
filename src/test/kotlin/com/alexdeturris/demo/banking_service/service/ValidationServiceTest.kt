package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.config.GoalAccountProperties
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountEntity
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import java.util.Optional

@UnitTest
class ValidationServiceTest {
    private val customerRepository: CustomerRepository = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val goalAccountRepository: GoalAccountRepository = mock()

    private val goalAccountProperties = GoalAccountProperties(limitPerMainAccount = 1)

    private val service = ValidationService(customerRepository, mainAccountRepository, goalAccountRepository, goalAccountProperties)

    @Test
    fun `Given an existing customer without a main account When main account creation request is sent Then no exception is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateMainAccountCreationRequest(customerId = customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(mainAccountRepository.existsByCustomerId(customerId)).thenReturn(false)

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given a customer that does not exist When main account creation request is sent Then exception thrown`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateMainAccountCreationRequest(customerId = customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(false)

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND.code)
        assertThat(thrown.message).contains(customerId)
        verify(mainAccountRepository, never()).existsByCustomerId(any())
    }

    @Test
    fun `Given a customer that already has a main account When request is sent Then creation is rejected`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateMainAccountCreationRequest(customerId = customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(mainAccountRepository.existsByCustomerId(customerId)).thenReturn(true)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.CUSTOMER_ALREADY_HAS_MAIN_ACCOUNT.code)
        assertThat(thrown.message).contains(customerId)
    }

    @Test
    fun `Given an existing customer owning the parent main account below the goal account limit When goal account creation request is sent Then no exception is thrown`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = request.customerId))
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(ownedAccount))
        whenever(goalAccountRepository.countByMainAccountId(request.mainAccountId)).thenReturn(0)

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given a parent main account that does not exist When goal account creation request is sent Then exception thrown`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.empty())

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code)
        assertThat(thrown.message).contains(request.mainAccountId.toString())
    }

    @Test
    fun `Given a parent main account that belongs to a different customer When goal account creation request is sent Then exception thrown`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val foreignAccount = generateMainAccountEntity()
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(foreignAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code)
        assertThat(thrown.message).contains(foreignAccount.id.toString(), request.customerId)
    }

    @Test
    fun `Given the goal account limit for the main account is reached When goal account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = request.customerId))
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(ownedAccount))
        whenever(goalAccountRepository.countByMainAccountId(request.mainAccountId)).thenReturn(1)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.GOAL_ACCOUNT_LIMIT_REACHED.code)
        assertThat(thrown.message).contains(request.mainAccountId.toString())
    }
}
