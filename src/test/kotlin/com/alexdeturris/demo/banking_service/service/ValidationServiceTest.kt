package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@UnitTest
class ValidationServiceTest {
    private val customerRepository: CustomerRepository = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val service = ValidationService(customerRepository, mainAccountRepository)

    @Test
    fun `Given a customer that does not exist When main account creation request is sent Then exception thrown`() {
        // Given
        val customerId = getRandomCustomerId()
        val request = mainAccountCreationRequest(customerId)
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
        val customerId = getRandomCustomerId()
        val request = mainAccountCreationRequest(customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(mainAccountRepository.existsByCustomerId(customerId)).thenReturn(true)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.CUSTOMER_ALREADY_HAS_MAIN_ACCOUNT.code)
        assertThat(thrown.message).contains(customerId)
    }

    private fun getRandomCustomerId() = (1..10).map { ('0'..'9').random() }.joinToString("")

    private fun mainAccountCreationRequest(customerId: String) =
        MainAccountCreationRequest(
            requestId = UUID.randomUUID().toString(),
            customerId = customerId,
            denomination = "PHP",
            clientTimestamp = Instant.now(),
            amount = BigDecimal("10000"),
        )
}
