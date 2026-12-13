package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator
import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.listener.MainAccountEntityListener
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import

@DataJpaTest
@Import(MainAccountEntityListener::class)
class MainAccountRepositoryTest {
    private val accountNumberGenerator = AccountNumberGenerator()

    @Autowired
    private lateinit var mainAccountRepository: MainAccountRepository

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Test
    fun `Given a persisted main account When finding by request id Then the entity is returned`() {
        // Given
        val request = generateMainAccountCreationRequest()
        `Arrange customer in db`(request.customerId)
        val saved = mainAccountRepository.save(MainAccountEntity.from(request, TIMESTAMP, accountNumberGenerator.generate()))

        // When
        val result = mainAccountRepository.findByRequestId(request.requestId)

        // Then
        assertThat(result).isNotNull
        assertThat(result!!.id).isEqualTo(saved.id)
        assertThat(result.requestId).isEqualTo(request.requestId)
        assertThat(result.customerId).isEqualTo(request.customerId)
    }

    @Test
    fun `Given a persisted main account When finding by customer id Then the entity is returned`() {
        // Given
        val request = generateMainAccountCreationRequest()
        `Arrange customer in db`(request.customerId)
        val saved = mainAccountRepository.save(MainAccountEntity.from(request, TIMESTAMP, accountNumberGenerator.generate()))

        // When
        val result = mainAccountRepository.findByCustomerId(request.customerId)

        // Then
        assertThat(result).isNotNull
        assertThat(result!!.id).isEqualTo(saved.id)
        assertThat(result.customerId).isEqualTo(request.customerId)
    }

    @Test
    fun `Given a persisted main account for a customer When checking existence by customer id Then it exists`() {
        // Given
        val request = generateMainAccountCreationRequest()
        `Arrange customer in db`(request.customerId)
        mainAccountRepository.save(MainAccountEntity.from(request, TIMESTAMP, accountNumberGenerator.generate()))

        // When
        val result = mainAccountRepository.existsByCustomerId(request.customerId)

        // Then
        assertThat(result).isTrue()
    }

    private fun `Arrange customer in db`(customerId: String) {
        customerRepository.save(
            CustomerEntity(
                id = customerId,
                name = "Repository Test Customer",
                createdAt = TIMESTAMP,
                updatedAt = TIMESTAMP,
            ),
        )
    }
}
