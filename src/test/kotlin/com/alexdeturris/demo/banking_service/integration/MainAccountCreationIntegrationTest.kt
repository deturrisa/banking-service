package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.math.BigDecimal
import java.time.Instant

@SpringBootTest
class MainAccountCreationIntegrationTest {
    @Autowired
    private lateinit var mainAccountService: MainAccountService

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Autowired
    private lateinit var mainAccountRepository: MainAccountRepository

    @Autowired
    private lateinit var transactionSnapshotRepository: TransactionSnapshotRepository

    @Test
    fun `Given a seeded customer When main account creation runs Then the account and credit snapshot are committed to the database`() {
        // Given
        val customerId = generateCustomerId()
        val timestamp = TestFixtures.TIMESTAMP

        val request = generateMainAccountCreationRequest(customerId = customerId)

        `Arrange customer in db`(customerId, timestamp)

        // When
        val result = mainAccountService.create(request)

        // Then
        val savedAccount = mainAccountRepository.findByRequestId(request.requestId)
        assertThat(savedAccount).isNotNull
        assertThat(savedAccount!!.id).isEqualTo(result.id)
        assertThat(savedAccount.customerId).isEqualTo(customerId)
        assertThat(savedAccount.accountNumber).isEqualTo(result.accountNumber)
        assertThat(savedAccount.status).isEqualTo(AccountStatus.ACTIVE)
        assertThat(savedAccount.denomination).isEqualTo("PHP")
        assertThat(savedAccount.requestId).isEqualTo(request.requestId)

        val savedSnapshot = transactionSnapshotRepository.findByRequestId(request.requestId)
        assertThat(savedSnapshot).isNotNull
        assertThat(savedSnapshot!!.type).isEqualTo(TransactionType.CREDIT)
        assertThat(savedSnapshot.operationType).isEqualTo(OperationType.CREATE_MAIN_ACCOUNT)
        assertThat(savedSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
        assertThat(savedSnapshot.amount).isEqualByComparingTo(BigDecimal("10000"))
        assertThat(savedSnapshot.accountId).isEqualTo(result.id)
        assertThat(savedSnapshot.requestId).isEqualTo(request.requestId)
    }

    private fun `Arrange customer in db`(
        customerId: String,
        timestamp: Instant,
    ) {
        customerRepository.save(
            CustomerEntity(
                id = customerId,
                name = "Integration Test Customer",
                createdAt = timestamp,
                updatedAt = timestamp,
            ),
        )
    }
}
