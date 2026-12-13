package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.BalanceService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateDepositRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.math.BigDecimal
import java.time.Instant

@SpringBootTest
class MainAccountDepositIntegrationTest {
    @Autowired
    private lateinit var mainAccountService: MainAccountService

    @Autowired
    private lateinit var balanceService: BalanceService

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Autowired
    private lateinit var transactionSnapshotRepository: TransactionSnapshotRepository

    @Test
    fun `Given a main account with an initial balance When a deposit is made Then a credit snapshot is committed and the balance increases`() {
        // Given
        val customerId = generateCustomerId()
        `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
        val mainAccount =
            mainAccountService.create(
                generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")),
            )
        val request =
            generateDepositRequest(
                customerId = customerId,
                accountId = mainAccount.id,
                amount = BigDecimal("2500"),
            )

        // When
        val result = mainAccountService.deposit(request)

        // Then
        val savedSnapshot = transactionSnapshotRepository.findAllByRequestId(request.requestId).single()
        assertThat(savedSnapshot).isNotNull
        assertThat(savedSnapshot!!.id).isEqualTo(result.id)
        assertThat(savedSnapshot.type).isEqualTo(TransactionType.CREDIT)
        assertThat(savedSnapshot.operationType).isEqualTo(OperationType.DEPOSIT)
        assertThat(savedSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
        assertThat(savedSnapshot.amount).isEqualByComparingTo(BigDecimal("2500"))
        assertThat(savedSnapshot.accountId).isEqualTo(mainAccount.id)
        assertThat(savedSnapshot.requestId).isEqualTo(request.requestId)
        assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("12500"))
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
