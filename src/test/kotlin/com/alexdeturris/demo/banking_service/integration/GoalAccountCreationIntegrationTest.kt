package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.GoalAccountService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.math.BigDecimal
import java.time.Instant

@SpringBootTest
class GoalAccountCreationIntegrationTest {
    @Autowired
    private lateinit var mainAccountService: MainAccountService

    @Autowired
    private lateinit var goalAccountService: GoalAccountService

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Autowired
    private lateinit var mainAccountRepository: MainAccountRepository

    @Autowired
    private lateinit var goalAccountRepository: GoalAccountRepository

    @Autowired
    private lateinit var transactionSnapshotRepository: TransactionSnapshotRepository

    @Test
    fun `Given a seeded customer and a main account When a goal account with zero balance is created Then the goal account and zero credit snapshot are committed`() {
        // Given
        val customerId = generateCustomerId()
        val timestamp = TestFixtures.TIMESTAMP
        `Arrange customer in db`(customerId, timestamp)
        val mainAccount = mainAccountService.create(generateMainAccountCreationRequest(customerId = customerId, amount = null))
        val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = null)

        // When
        val result = goalAccountService.create(request)

        // Then
        val savedGoalAccount = goalAccountRepository.findByRequestId(request.requestId)
        assertThat(savedGoalAccount).isNotNull
        assertThat(savedGoalAccount!!.id).isEqualTo(result.id)
        assertThat(savedGoalAccount.customerId).isEqualTo(customerId)
        assertThat(savedGoalAccount.mainAccountId).isEqualTo(mainAccount.id)
        assertThat(savedGoalAccount.status).isEqualTo(AccountStatus.ACTIVE)
        assertThat(savedGoalAccount.denomination).isEqualTo("PHP")
        assertThat(savedGoalAccount.requestId).isEqualTo(request.requestId)

        val creditSnapshot = transactionSnapshotRepository.findByRequestId(request.requestId)
        assertThat(creditSnapshot).isNotNull
        assertThat(creditSnapshot!!.type).isEqualTo(TransactionType.CREDIT)
        assertThat(creditSnapshot.operationType).isEqualTo(OperationType.CREATE_GOAL_ACCOUNT)
        assertThat(creditSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
        assertThat(creditSnapshot.amount).isEqualByComparingTo(BigDecimal.ZERO)
        assertThat(creditSnapshot.accountId).isEqualTo(result.id)
    }

    @Test
    fun `Given a seeded customer and a main account When a goal account with an initial balance is created Then the goal account is credited and the main account is debited`() {
        // Given
        val customerId = generateCustomerId()
        val timestamp = TestFixtures.TIMESTAMP
        val initialBalance = BigDecimal("4000")
        `Arrange customer in db`(customerId, timestamp)
        val mainAccount = mainAccountService.create(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)

        // When
        val result = goalAccountService.create(request)

        // Then
        val savedGoalAccount = goalAccountRepository.findByRequestId(request.requestId)
        assertThat(savedGoalAccount).isNotNull
        assertThat(savedGoalAccount!!.id).isEqualTo(result.id)
        assertThat(savedGoalAccount.mainAccountId).isEqualTo(mainAccount.id)
        assertThat(savedGoalAccount.status).isEqualTo(AccountStatus.ACTIVE)

        val creditSnapshot = transactionSnapshotRepository.findByRequestId(request.requestId)
        assertThat(creditSnapshot).isNotNull
        assertThat(creditSnapshot!!.type).isEqualTo(TransactionType.CREDIT)
        assertThat(creditSnapshot.operationType).isEqualTo(OperationType.CREATE_GOAL_ACCOUNT)
        assertThat(creditSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
        assertThat(creditSnapshot.amount).isEqualByComparingTo(initialBalance)
        assertThat(creditSnapshot.accountId).isEqualTo(result.id)

        val debitSnapshot = transactionSnapshotRepository.findByRequestId("${request.requestId}-DEBIT")
        assertThat(debitSnapshot).isNotNull
        assertThat(debitSnapshot!!.type).isEqualTo(TransactionType.DEBIT)
        assertThat(debitSnapshot.operationType).isEqualTo(OperationType.CREATE_GOAL_ACCOUNT)
        assertThat(debitSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
        assertThat(debitSnapshot.amount).isEqualByComparingTo(initialBalance)
        assertThat(debitSnapshot.accountId).isEqualTo(mainAccount.id)
    }

    @Test
    fun `Given a seeded customer and a main account When two goal accounts are created one with zero balance and one with an initial balance Then both are committed with the correct snapshots`() {
        // Given
        val customerId = generateCustomerId()
        val timestamp = TestFixtures.TIMESTAMP
        val initialBalance = BigDecimal("3000")
        `Arrange customer in db`(customerId, timestamp)
        val mainAccount = mainAccountService.create(generateMainAccountCreationRequest(customerId = customerId))
        val zeroBalanceRequest = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = null)
        val fundedRequest = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)

        // When
        val zeroBalanceAccount = goalAccountService.create(zeroBalanceRequest)
        val fundedAccount = goalAccountService.create(fundedRequest)

        // Then
        assertThat(goalAccountRepository.countByMainAccountId(mainAccount.id)).isEqualTo(2)

        val savedZeroBalance = goalAccountRepository.findByRequestId(zeroBalanceRequest.requestId)
        assertThat(savedZeroBalance).isNotNull
        assertThat(savedZeroBalance!!.id).isEqualTo(zeroBalanceAccount.id)
        assertThat(savedZeroBalance.mainAccountId).isEqualTo(mainAccount.id)

        val savedFunded = goalAccountRepository.findByRequestId(fundedRequest.requestId)
        assertThat(savedFunded).isNotNull
        assertThat(savedFunded!!.id).isEqualTo(fundedAccount.id)
        assertThat(savedFunded.mainAccountId).isEqualTo(mainAccount.id)

        val zeroBalanceCredit = transactionSnapshotRepository.findByRequestId(zeroBalanceRequest.requestId)
        assertThat(zeroBalanceCredit).isNotNull
        assertThat(zeroBalanceCredit!!.type).isEqualTo(TransactionType.CREDIT)
        assertThat(zeroBalanceCredit.amount).isEqualByComparingTo(BigDecimal.ZERO)
        assertThat(zeroBalanceCredit.accountId).isEqualTo(zeroBalanceAccount.id)

        val fundedCredit = transactionSnapshotRepository.findByRequestId(fundedRequest.requestId)
        assertThat(fundedCredit).isNotNull
        assertThat(fundedCredit!!.type).isEqualTo(TransactionType.CREDIT)
        assertThat(fundedCredit.amount).isEqualByComparingTo(initialBalance)
        assertThat(fundedCredit.accountId).isEqualTo(fundedAccount.id)

        val fundedDebit = transactionSnapshotRepository.findByRequestId("${fundedRequest.requestId}-DEBIT")
        assertThat(fundedDebit).isNotNull
        assertThat(fundedDebit!!.type).isEqualTo(TransactionType.DEBIT)
        assertThat(fundedDebit.amount).isEqualByComparingTo(initialBalance)
        assertThat(fundedDebit.accountId).isEqualTo(mainAccount.id)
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
