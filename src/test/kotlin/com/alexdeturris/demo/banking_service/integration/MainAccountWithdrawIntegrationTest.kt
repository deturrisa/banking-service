package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.WithdrawRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.BalanceService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateWithdrawRequest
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
class MainAccountWithdrawIntegrationTest {
    @Autowired
    private lateinit var mainAccountService: MainAccountService

    @Autowired
    private lateinit var balanceService: BalanceService

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Autowired
    private lateinit var transactionSnapshotRepository: TransactionSnapshotRepository

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Nested
    inner class HappyPaths {
        @Test
        fun `Given a main account with a balance When a withdrawal is made Then a debit snapshot is committed and the balance decreases`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000"))
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request =
                generateWithdrawRequest(
                    customerId = customerId,
                    accountId = mainAccount.id,
                    amount = BigDecimal("2500"),
                )

            // When
            val result = mainAccountService.withdraw(request)

            // Then
            val savedSnapshot = transactionSnapshotRepository.findAllByRequestId(request.requestId).single()
            assertThat(savedSnapshot).isNotNull
            assertThat(savedSnapshot.id).isEqualTo(result.id)
            assertThat(savedSnapshot.type).isEqualTo(TransactionType.DEBIT)
            assertThat(savedSnapshot.operationType).isEqualTo(OperationType.WITHDRAW)
            assertThat(savedSnapshot.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(savedSnapshot.amount).isEqualByComparingTo(BigDecimal("2500"))
            assertThat(savedSnapshot.accountId).isEqualTo(mainAccount.id)
            assertThat(savedSnapshot.requestId).isEqualTo(request.requestId)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("7500"))
        }
    }

    @Nested
    inner class UnhappyPaths {
        @Test
        fun `Given a withdrawal amount exceeding the main account balance When the withdrawal runs Then an insufficient funds error is thrown and the balance is unchanged`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000"))
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request =
                generateWithdrawRequest(
                    customerId = customerId,
                    accountId = mainAccount.id,
                    amount = BigDecimal("15000"),
                )

            // When
            val thrown = assertThrows<ValidationException> { mainAccountService.withdraw(request) }

            // Then
            assertThat(thrown.errorCode).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS.code)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("10000"))
            assertThat(transactionSnapshotRepository.findAllByRequestId(request.requestId)).isEmpty()
        }

        @Test
        fun `Given a requestId already used for a different operation When the withdrawal runs Then an idempotency conflict is thrown and the balance is unchanged`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000"))
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request =
                generateWithdrawRequest(
                    customerId = customerId,
                    accountId = mainAccount.id,
                    amount = BigDecimal("2500"),
                )
            transactionSnapshotRepository.save(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.CREDIT,
                    accountId = mainAccount.id,
                    amount = BigDecimal("1000"),
                    operationType = OperationType.DEPOSIT,
                    status = TransactionStatus.COMPLETED,
                    requestId = request.requestId,
                    timestamp = TestFixtures.TIMESTAMP,
                ),
            )

            // When
            val thrown = assertThrows<IdempotencyConflictException> { mainAccountService.withdraw(request) }

            // Then
            assertThat(thrown.errorCode).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("11000"))
        }

        @Test
        fun `Given two concurrent withdraw requests with the same requestId When the withdrawals run Then exactly one succeeds and the duplicate is rejected without debiting twice`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccountRequest = generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000"))
            val mainAccount = mainAccountService.create(mainAccountRequest)
            val request =
                generateWithdrawRequest(
                    customerId = customerId,
                    accountId = mainAccount.id,
                    amount = BigDecimal("2500"),
                )
            val startLatch = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            // When
            val first = executor.submit<WithdrawOutcome> { `Withdraw in its own transaction`(request, startLatch) }
            val second = executor.submit<WithdrawOutcome> { `Withdraw in its own transaction`(request, startLatch) }
            startLatch.countDown()
            val firstOutcome = first.get(10, TimeUnit.SECONDS)
            val secondOutcome = second.get(10, TimeUnit.SECONDS)
            executor.shutdown()

            // Then
            val succeeded = listOf(firstOutcome, secondOutcome).count { it is WithdrawOutcome.Withdrawn }
            val rejected = listOf(firstOutcome, secondOutcome).count { it is WithdrawOutcome.Rejected }
            assertThat(succeeded).isEqualTo(1)
            assertThat(rejected).isEqualTo(1)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("7500"))
            assertThat(transactionSnapshotRepository.findAllByAccountId(mainAccount.id))
                .filteredOn { it.operationType == OperationType.WITHDRAW }
                .hasSize(1)

            // When the client retries the rejected request
            val retry = `Withdraw in its own transaction`(request, null)

            // Then
            assertThat(retry).isInstanceOf(WithdrawOutcome.Withdrawn::class.java)
            assertThat(transactionSnapshotRepository.findAllByAccountId(mainAccount.id))
                .filteredOn { it.operationType == OperationType.WITHDRAW }
                .hasSize(1)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("7500"))
        }

        @Test
        fun `Given two concurrent withdrawals exceeding the main account balance When both are executed Then only one succeeds and the balance does not go negative`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount =
                mainAccountService.create(
                    generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("100")),
                )
            val first =
                generateWithdrawRequest(
                    customerId = customerId,
                    accountId = mainAccount.id,
                    amount = BigDecimal("80"),
                )
            val second =
                generateWithdrawRequest(
                    customerId = customerId,
                    accountId = mainAccount.id,
                    amount = BigDecimal("80"),
                )
            val startLatch = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            // When
            val firstOutcome = executor.submit<WithdrawOutcome> { `Withdraw in its own transaction`(first, startLatch) }
            val secondOutcome = executor.submit<WithdrawOutcome> { `Withdraw in its own transaction`(second, startLatch) }
            startLatch.countDown()
            val firstResult = firstOutcome.get(10, TimeUnit.SECONDS)
            val secondResult = secondOutcome.get(10, TimeUnit.SECONDS)
            executor.shutdown()

            // Then
            val succeeded = listOf(firstResult, secondResult).count { it is WithdrawOutcome.Withdrawn }
            assertThat(succeeded).isEqualTo(1)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("20"))
            assertThat(transactionSnapshotRepository.findAllByAccountId(mainAccount.id))
                .filteredOn { it.operationType == OperationType.WITHDRAW }
                .hasSize(1)
        }
    }

    private fun `Withdraw in its own transaction`(
        request: WithdrawRequest,
        startLatch: CountDownLatch?,
    ): WithdrawOutcome {
        startLatch?.await()
        val transactionTemplate =
            TransactionTemplate(transactionManager).apply {
                propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
            }
        return try {
            transactionTemplate.execute { mainAccountService.withdraw(request) }
            WithdrawOutcome.Withdrawn
        } catch (exception: DataIntegrityViolationException) {
            WithdrawOutcome.Rejected
        } catch (exception: ValidationException) {
            WithdrawOutcome.Rejected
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

    private sealed interface WithdrawOutcome {
        data object Withdrawn : WithdrawOutcome

        data object Rejected : WithdrawOutcome
    }
}
