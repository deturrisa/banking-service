package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.GoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.BalanceService
import com.alexdeturris.demo.banking_service.service.GoalAccountService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest
class GoalAccountCloseIntegrationTest {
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

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var balanceService: BalanceService

    @Nested
    inner class HappyPaths {
        @Test
        fun `Given an active goal account with a balance When the goal account is closed Then the balance is swept to the main account and the goal account is closed`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("4000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val goalAccountRequest = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)
            val goalAccount = goalAccountService.create(goalAccountRequest)
            val request = generateGoalAccountCloseRequest(goalAccountId = goalAccount.id, customerId = customerId)

            // When
            val result = goalAccountService.close(request)

            // Then
            val closedGoalAccount = goalAccountRepository.findById(goalAccount.id).orElseThrow()
            assertThat(closedGoalAccount.status).isEqualTo(AccountStatus.CLOSED)
            assertThat(result.status).isEqualTo(AccountStatus.CLOSED)

            val debitSnapshot =
                transactionSnapshotRepository
                    .findAllByRequestId(request.requestId)
                    .single { it.type == TransactionType.DEBIT }
            assertThat(debitSnapshot.type).isEqualTo(TransactionType.DEBIT)
            assertThat(debitSnapshot.operationType).isEqualTo(OperationType.CLOSE_GOAL_ACCOUNT)
            assertThat(debitSnapshot.amount).isEqualByComparingTo(initialBalance)
            assertThat(debitSnapshot.accountId).isEqualTo(goalAccount.id)

            val creditSnapshot =
                transactionSnapshotRepository
                    .findAllByRequestId(request.requestId)
                    .single { it.type == TransactionType.CREDIT }
            assertThat(creditSnapshot.type).isEqualTo(TransactionType.CREDIT)
            assertThat(creditSnapshot.operationType).isEqualTo(OperationType.CLOSE_GOAL_ACCOUNT)
            assertThat(creditSnapshot.amount).isEqualByComparingTo(initialBalance)
            assertThat(creditSnapshot.accountId).isEqualTo(mainAccount.id)
        }
    }

    @Nested
    inner class UnhappyPaths {
        @Test
        fun `Given two concurrent close requests with the same requestId When the goal account is closed Then exactly one succeeds and the duplicate is rejected without sweeping twice`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("4000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val goalAccountRequest = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)
            val goalAccount = goalAccountService.create(goalAccountRequest)
            val request = generateGoalAccountCloseRequest(goalAccountId = goalAccount.id, customerId = customerId)
            val startLatch = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            // When
            val first = executor.submit<GoalAccountCloseOutcome> { `Close goal account in its own transaction`(request, startLatch) }
            val second = executor.submit<GoalAccountCloseOutcome> { `Close goal account in its own transaction`(request, startLatch) }
            startLatch.countDown()
            val firstOutcome = first.get(10, TimeUnit.SECONDS)
            val secondOutcome = second.get(10, TimeUnit.SECONDS)
            executor.shutdown()

            // Then
            val succeeded = listOf(firstOutcome, secondOutcome).count { it is GoalAccountCloseOutcome.Closed }
            val rejected = listOf(firstOutcome, secondOutcome).count { it is GoalAccountCloseOutcome.Rejected }
            assertThat(succeeded).isEqualTo(1)
            assertThat(rejected).isEqualTo(1)
            assertThat(goalAccountRepository.findById(goalAccount.id).orElseThrow().status).isEqualTo(AccountStatus.CLOSED)
            assertThat(transactionSnapshotRepository.findAllByAccountId(goalAccount.id))
                .filteredOn { it.operationType == OperationType.CLOSE_GOAL_ACCOUNT }
                .hasSize(1)
        }

        @Test
        fun `Given two concurrent close requests for the same goal account with different request ids When both run Then only one succeeds and the balance is swept once`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("4000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount = mainAccountService.create(generateMainAccountCreationRequest(customerId = customerId))
            val goalAccount =
                goalAccountService.create(
                    generateGoalAccountCreationRequest(
                        customerId = customerId,
                        mainAccountId = mainAccount.id,
                        initialBalance = initialBalance,
                    ),
                )
            val first = generateGoalAccountCloseRequest(goalAccountId = goalAccount.id, customerId = customerId)
            val second = generateGoalAccountCloseRequest(goalAccountId = goalAccount.id, customerId = customerId)
            val startLatch = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            // When
            val firstOutcome = executor.submit<GoalAccountCloseOutcome> { `Close goal account in its own transaction`(first, startLatch) }
            val secondOutcome = executor.submit<GoalAccountCloseOutcome> { `Close goal account in its own transaction`(second, startLatch) }
            startLatch.countDown()
            val firstResult = firstOutcome.get(10, TimeUnit.SECONDS)
            val secondResult = secondOutcome.get(10, TimeUnit.SECONDS)
            executor.shutdown()

            // Then
            val succeeded = listOf(firstResult, secondResult).count { it is GoalAccountCloseOutcome.Closed }
            assertThat(succeeded).isEqualTo(1)
            assertThat(goalAccountRepository.findById(goalAccount.id).orElseThrow().status).isEqualTo(AccountStatus.CLOSED)
            assertThat(transactionSnapshotRepository.findAllByAccountId(goalAccount.id))
                .filteredOn { it.operationType == OperationType.CLOSE_GOAL_ACCOUNT }
                .hasSize(1)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("10000"))
        }

        @Test
        fun `Given a requestId already used for a different operation When the goal account is closed Then an idempotency conflict is thrown and the account stays active`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("4000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val goalAccountRequest = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)
            val goalAccount = goalAccountService.create(goalAccountRequest)
            val request = generateGoalAccountCloseRequest(goalAccountId = goalAccount.id, customerId = customerId)
            transactionSnapshotRepository.save(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.CREDIT,
                    accountId = goalAccount.id,
                    amount = BigDecimal("1000"),
                    operationType = OperationType.DEPOSIT,
                    status = TransactionStatus.COMPLETED,
                    requestId = request.requestId,
                    timestamp = TestFixtures.TIMESTAMP,
                ),
            )

            // When
            val thrown = assertThrows<IdempotencyConflictException> { goalAccountService.close(request) }

            // Then
            assertThat(thrown.errorCode).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code)
            assertThat(goalAccountRepository.findById(goalAccount.id).orElseThrow().status).isEqualTo(AccountStatus.ACTIVE)
        }
    }

    private fun `Close goal account in its own transaction`(
        request: GoalAccountCloseRequest,
        startLatch: CountDownLatch?,
    ): GoalAccountCloseOutcome {
        startLatch?.await()
        val transactionTemplate =
            TransactionTemplate(transactionManager).apply {
                propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
            }
        return try {
            transactionTemplate.execute { goalAccountService.close(request) }
            GoalAccountCloseOutcome.Closed
        } catch (exception: DataIntegrityViolationException) {
            GoalAccountCloseOutcome.Rejected
        } catch (exception: ValidationException) {
            GoalAccountCloseOutcome.Rejected
        }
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

    private sealed interface GoalAccountCloseOutcome {
        data object Closed : GoalAccountCloseOutcome

        data object Rejected : GoalAccountCloseOutcome
    }
}
