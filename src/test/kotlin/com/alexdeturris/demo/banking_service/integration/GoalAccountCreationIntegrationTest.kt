package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.BalanceService
import com.alexdeturris.demo.banking_service.service.GoalAccountService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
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

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var balanceService: BalanceService

    @Nested
    inner class HappyPaths {
        @Test
        fun `Given a seeded customer and a main account When a goal account with zero balance is created Then the goal account and zero credit snapshot are committed`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId, amount = null)
            val mainAccount = mainAccountService.create(mainAccountRequest)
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

            val creditSnapshot =
                transactionSnapshotRepository
                    .findAllByRequestId(request.requestId)
                    .single { it.type == TransactionType.CREDIT }
            assertThat(creditSnapshot.type).isEqualTo(TransactionType.CREDIT)
            assertThat(creditSnapshot.operationType).isEqualTo(OperationType.CREATE_GOAL_ACCOUNT)
            assertThat(creditSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(creditSnapshot.amount).isEqualByComparingTo(BigDecimal.ZERO)
            assertThat(creditSnapshot.accountId).isEqualTo(result.id)
        }

        @Test
        fun `Given a seeded customer and a main account When a goal account with an initial balance is created Then the goal account is credited and the main account is debited`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("4000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)

            // When
            val result = goalAccountService.create(request)

            // Then
            val savedGoalAccount = goalAccountRepository.findByRequestId(request.requestId)
            assertThat(savedGoalAccount).isNotNull
            assertThat(savedGoalAccount!!.id).isEqualTo(result.id)
            assertThat(savedGoalAccount.mainAccountId).isEqualTo(mainAccount.id)
            assertThat(savedGoalAccount.status).isEqualTo(AccountStatus.ACTIVE)

            val creditSnapshot =
                transactionSnapshotRepository
                    .findAllByRequestId(request.requestId)
                    .single { it.type == TransactionType.CREDIT }
            assertThat(creditSnapshot.type).isEqualTo(TransactionType.CREDIT)
            assertThat(creditSnapshot.operationType).isEqualTo(OperationType.CREATE_GOAL_ACCOUNT)
            assertThat(creditSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(creditSnapshot.amount).isEqualByComparingTo(initialBalance)
            assertThat(creditSnapshot.accountId).isEqualTo(result.id)

            val debitSnapshot =
                transactionSnapshotRepository
                    .findAllByRequestId(request.requestId)
                    .single { it.type == TransactionType.DEBIT }
            assertThat(debitSnapshot.type).isEqualTo(TransactionType.DEBIT)
            assertThat(debitSnapshot.operationType).isEqualTo(OperationType.CREATE_GOAL_ACCOUNT)
            assertThat(debitSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(debitSnapshot.amount).isEqualByComparingTo(initialBalance)
            assertThat(debitSnapshot.accountId).isEqualTo(mainAccount.id)
        }

        @Test
        fun `Given a seeded customer and a main account When two goal accounts are created one with zero balance and one with an initial balance Then both are committed with the correct snapshots`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("3000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val zeroBalanceRequest = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = null)
            val fundedRequest = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)

            // When
            val zeroBalanceAccount = goalAccountService.create(zeroBalanceRequest)
            val fundedAccount = goalAccountService.create(fundedRequest)

            // Then
            assertThat(goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)).isEqualTo(2)

            val savedZeroBalance = goalAccountRepository.findByRequestId(zeroBalanceRequest.requestId)
            assertThat(savedZeroBalance).isNotNull
            assertThat(savedZeroBalance!!.id).isEqualTo(zeroBalanceAccount.id)
            assertThat(savedZeroBalance.mainAccountId).isEqualTo(mainAccount.id)

            val savedFunded = goalAccountRepository.findByRequestId(fundedRequest.requestId)
            assertThat(savedFunded).isNotNull
            assertThat(savedFunded!!.id).isEqualTo(fundedAccount.id)
            assertThat(savedFunded.mainAccountId).isEqualTo(mainAccount.id)

            val zeroBalanceCredit =
                transactionSnapshotRepository
                    .findAllByRequestId(zeroBalanceRequest.requestId)
                    .single { it.type == TransactionType.CREDIT }
            assertThat(zeroBalanceCredit.type).isEqualTo(TransactionType.CREDIT)
            assertThat(zeroBalanceCredit.amount).isEqualByComparingTo(BigDecimal.ZERO)
            assertThat(zeroBalanceCredit.accountId).isEqualTo(zeroBalanceAccount.id)

            val fundedCredit =
                transactionSnapshotRepository
                    .findAllByRequestId(fundedRequest.requestId)
                    .single { it.type == TransactionType.CREDIT }
            assertThat(fundedCredit.type).isEqualTo(TransactionType.CREDIT)
            assertThat(fundedCredit.amount).isEqualByComparingTo(initialBalance)
            assertThat(fundedCredit.accountId).isEqualTo(fundedAccount.id)

            val fundedDebit =
                transactionSnapshotRepository
                    .findAllByRequestId(fundedRequest.requestId)
                    .single { it.type == TransactionType.DEBIT }
            assertThat(fundedDebit.type).isEqualTo(TransactionType.DEBIT)
            assertThat(fundedDebit.amount).isEqualByComparingTo(initialBalance)
            assertThat(fundedDebit.accountId).isEqualTo(mainAccount.id)
        }
    }

    @Nested
    inner class UnhappyPaths {
        @Test
        fun `Given two concurrent requests with the same requestId When goal account creation runs Then the database rejects the duplicate and the retry returns the original account`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("4000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)
            val startLatch = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            // When
            val first = executor.submit<GoalAccountCreationOutcome> { `Create goal account in its own transaction`(request, startLatch) }
            val second = executor.submit<GoalAccountCreationOutcome> { `Create goal account in its own transaction`(request, startLatch) }
            startLatch.countDown()
            val firstOutcome = first.get(10, TimeUnit.SECONDS)
            val secondOutcome = second.get(10, TimeUnit.SECONDS)
            executor.shutdown()

            // Then
            val succeeded = listOf(firstOutcome, secondOutcome).count { it is GoalAccountCreationOutcome.Created }
            val rejected = listOf(firstOutcome, secondOutcome).count { it is GoalAccountCreationOutcome.Rejected }
            assertThat(succeeded).isEqualTo(1)
            assertThat(rejected).isEqualTo(1)

            val winner = listOf(firstOutcome, secondOutcome).filterIsInstance<GoalAccountCreationOutcome.Created>().single()
            assertThat(goalAccountRepository.findByRequestId(request.requestId)).isNotNull
            assertThat(goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)).isEqualTo(1)
            assertThat(transactionSnapshotRepository.findAllByAccountId(winner.accountId))
                .filteredOn { it.operationType == OperationType.CREATE_GOAL_ACCOUNT }
                .hasSize(1)

            // When the client retries the rejected request
            val retry = `Create goal account in its own transaction`(request, null)

            // Then
            assertThat(retry).isInstanceOf(GoalAccountCreationOutcome.Created::class.java)
            assertThat((retry as GoalAccountCreationOutcome.Created).accountId).isEqualTo(winner.accountId)
            assertThat(goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)).isEqualTo(1)
        }

        @Test
        fun `Given a requestId already used for goal account creation When the request is retried Then the original goal account is returned without creating a duplicate`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("4000")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = initialBalance)
            val original = goalAccountService.create(request)

            // When
            val replay = goalAccountService.create(request)

            // Then
            assertThat(replay.id).isEqualTo(original.id)
            assertThat(goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)).isEqualTo(1)
            assertThat(transactionSnapshotRepository.findAllByAccountId(original.id))
                .filteredOn { it.operationType == OperationType.CREATE_GOAL_ACCOUNT }
                .hasSize(1)
        }

        @Test
        fun `Given a requestId already used for a different operation When goal account creation is requested Then an idempotency conflict is thrown and nothing is persisted`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = BigDecimal("4000"))
            transactionSnapshotRepository.save(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.CREDIT,
                    accountId = mainAccount.id,
                    amount = BigDecimal("10000"),
                    operationType = OperationType.DEPOSIT,
                    status = TransactionStatus.COMPLETED,
                    requestId = request.requestId,
                    timestamp = TestFixtures.TIMESTAMP,
                ),
            )

            // When
            val thrown = assertThrows<IdempotencyConflictException> { goalAccountService.create(request) }

            // Then
            assertThat(thrown.errorCode).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code)
            assertThat(goalAccountRepository.findByRequestId(request.requestId)).isNull()
            assertThat(goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)).isZero()
        }

        @Test
        fun `Given the parent main account does not exist When goal account creation is requested Then a record not found error is thrown and nothing is persisted`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = UUID.randomUUID())

            // When
            val thrown = assertThrows<RecordDoesNotExistException> { goalAccountService.create(request) }

            // Then
            assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code)
            assertThat(goalAccountRepository.findByRequestId(request.requestId)).isNull()
        }

        @Test
        fun `Given the initial balance exceeds the main account balance When goal account creation is requested Then an insufficient funds error is thrown and nothing is persisted`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("1000"))
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request = generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id, initialBalance = BigDecimal("5000"))

            // When
            val thrown = assertThrows<ValidationException> { goalAccountService.create(request) }

            // Then
            assertThat(thrown.errorCode).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS.code)
            assertThat(goalAccountRepository.findByRequestId(request.requestId)).isNull()
            assertThat(goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)).isZero()
        }

        @Test
        fun `Given two concurrent funded goal account creations exceeding the main account balance When both run Then only one succeeds and the balance does not go negative`() {
            // Given
            val customerId = generateCustomerId()
            val initialBalance = BigDecimal("80")
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount =
                mainAccountService.create(
                    generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("100")),
                )
            val first =
                generateGoalAccountCreationRequest(
                    customerId = customerId,
                    mainAccountId = mainAccount.id,
                    initialBalance = initialBalance,
                )
            val second =
                generateGoalAccountCreationRequest(
                    customerId = customerId,
                    mainAccountId = mainAccount.id,
                    initialBalance = initialBalance,
                )
            val startLatch = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            // When
            val firstOutcome = executor.submit<GoalAccountCreationOutcome> { `Create goal account in its own transaction`(first, startLatch) }
            val secondOutcome = executor.submit<GoalAccountCreationOutcome> { `Create goal account in its own transaction`(second, startLatch) }
            startLatch.countDown()
            val firstResult = firstOutcome.get(10, TimeUnit.SECONDS)
            val secondResult = secondOutcome.get(10, TimeUnit.SECONDS)
            executor.shutdown()

            // Then
            val succeeded = listOf(firstResult, secondResult).count { it is GoalAccountCreationOutcome.Created }
            assertThat(succeeded).isEqualTo(1)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("20"))
            assertThat(goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)).isEqualTo(1)
        }

        private fun `Create goal account in its own transaction`(
            request: GoalAccountCreationRequest,
            startLatch: CountDownLatch?,
        ): GoalAccountCreationOutcome {
            startLatch?.await()
            val transactionTemplate =
                TransactionTemplate(transactionManager).apply {
                    propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
                }
            return try {
                val account = requireNotNull(transactionTemplate.execute { goalAccountService.create(request) })
                GoalAccountCreationOutcome.Created(account.id)
            } catch (exception: DataIntegrityViolationException) {
                GoalAccountCreationOutcome.Rejected
            } catch (exception: ValidationException) {
                GoalAccountCreationOutcome.Rejected
            }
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

    private sealed interface GoalAccountCreationOutcome {
        data class Created(
            val accountId: UUID,
        ) : GoalAccountCreationOutcome

        data object Rejected : GoalAccountCreationOutcome
    }
}
