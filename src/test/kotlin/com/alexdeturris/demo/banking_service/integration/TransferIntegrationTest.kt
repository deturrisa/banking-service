package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.BalanceService
import com.alexdeturris.demo.banking_service.service.GoalAccountService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.service.TransferService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransferRequest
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
class TransferIntegrationTest {
    @Autowired
    private lateinit var transferService: TransferService

    @Autowired
    private lateinit var mainAccountService: MainAccountService

    @Autowired
    private lateinit var goalAccountService: GoalAccountService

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
        fun `Given a main account with a balance When a transfer to a goal account is made Then both legs are committed and the balances move`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount =
                mainAccountService.create(generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")))
            val goalAccount =
                goalAccountService.create(
                    generateGoalAccountCreationRequest(
                        customerId = customerId,
                        mainAccountId = mainAccount.id,
                    ),
                )
            val request =
                generateTransferRequest(
                    customerId = customerId,
                    sourceAccountId = mainAccount.id,
                    destinationAccountId = goalAccount.id,
                    amount = BigDecimal("2500"),
                )

            // When
            val result = transferService.transfer(request)

            // Then
            val sourceLeg = transactionSnapshotRepository.findByRequestId(request.requestId)
            assertThat(sourceLeg).isNotNull
            assertThat(sourceLeg!!.id).isEqualTo(result.id)
            assertThat(sourceLeg.type).isEqualTo(TransactionType.DEBIT)
            assertThat(sourceLeg.operationType).isEqualTo(OperationType.TRANSFER)
            assertThat(sourceLeg.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(sourceLeg.amount).isEqualByComparingTo(BigDecimal("2500"))
            assertThat(sourceLeg.accountId).isEqualTo(mainAccount.id)

            val destinationLeg = transactionSnapshotRepository.findByRequestId("${request.requestId}-CREDIT")
            assertThat(destinationLeg).isNotNull
            assertThat(destinationLeg!!.type).isEqualTo(TransactionType.CREDIT)
            assertThat(destinationLeg.operationType).isEqualTo(OperationType.TRANSFER)
            assertThat(destinationLeg.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(destinationLeg.amount).isEqualByComparingTo(BigDecimal("2500"))
            assertThat(destinationLeg.accountId).isEqualTo(goalAccount.id)

            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("7500"))
            assertThat(balanceService.getGoalAccountBalance(goalAccount.id)).isEqualByComparingTo(BigDecimal("2500"))
        }

        @Test
        fun `Given a funded goal account When a transfer to another goal account is made Then both legs are committed and the balances move`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount =
                mainAccountService.create(generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")))
            val sourceGoalAccount =
                goalAccountService.create(
                    generateGoalAccountCreationRequest(
                        customerId = customerId,
                        mainAccountId = mainAccount.id,
                        initialBalance = BigDecimal("5000"),
                    ),
                )
            val destinationGoalAccount =
                goalAccountService.create(
                    generateGoalAccountCreationRequest(
                        customerId = customerId,
                        mainAccountId = mainAccount.id,
                    ),
                )
            val request =
                generateTransferRequest(
                    customerId = customerId,
                    sourceAccountId = sourceGoalAccount.id,
                    destinationAccountId = destinationGoalAccount.id,
                    amount = BigDecimal("2000"),
                )

            // When
            val result = transferService.transfer(request)

            // Then
            val sourceLeg = transactionSnapshotRepository.findByRequestId(request.requestId)
            assertThat(sourceLeg).isNotNull
            assertThat(sourceLeg!!.id).isEqualTo(result.id)
            assertThat(sourceLeg.type).isEqualTo(TransactionType.DEBIT)
            assertThat(sourceLeg.operationType).isEqualTo(OperationType.TRANSFER)
            assertThat(sourceLeg.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(sourceLeg.amount).isEqualByComparingTo(BigDecimal("2000"))
            assertThat(sourceLeg.accountId).isEqualTo(sourceGoalAccount.id)

            val destinationLeg = transactionSnapshotRepository.findByRequestId("${request.requestId}-CREDIT")
            assertThat(destinationLeg).isNotNull
            assertThat(destinationLeg!!.type).isEqualTo(TransactionType.CREDIT)
            assertThat(destinationLeg.operationType).isEqualTo(OperationType.TRANSFER)
            assertThat(destinationLeg.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(destinationLeg.amount).isEqualByComparingTo(BigDecimal("2000"))
            assertThat(destinationLeg.accountId).isEqualTo(destinationGoalAccount.id)

            assertThat(balanceService.getGoalAccountBalance(sourceGoalAccount.id)).isEqualByComparingTo(BigDecimal("3000"))
            assertThat(balanceService.getGoalAccountBalance(destinationGoalAccount.id)).isEqualByComparingTo(BigDecimal("2000"))
        }

        @Test
        fun `Given a funded goal account When a transfer to the main account is made Then both legs are committed and the balances move`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount =
                mainAccountService.create(generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")))
            val goalAccount =
                goalAccountService.create(
                    generateGoalAccountCreationRequest(
                        customerId = customerId,
                        mainAccountId = mainAccount.id,
                        initialBalance = BigDecimal("5000"),
                    ),
                )
            val request =
                generateTransferRequest(
                    customerId = customerId,
                    sourceAccountId = goalAccount.id,
                    destinationAccountId = mainAccount.id,
                    amount = BigDecimal("2000"),
                )

            // When
            val result = transferService.transfer(request)

            // Then
            val sourceLeg = transactionSnapshotRepository.findByRequestId(request.requestId)
            assertThat(sourceLeg).isNotNull
            assertThat(sourceLeg!!.id).isEqualTo(result.id)
            assertThat(sourceLeg.type).isEqualTo(TransactionType.DEBIT)
            assertThat(sourceLeg.operationType).isEqualTo(OperationType.TRANSFER)
            assertThat(sourceLeg.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(sourceLeg.amount).isEqualByComparingTo(BigDecimal("2000"))
            assertThat(sourceLeg.accountId).isEqualTo(goalAccount.id)

            val destinationLeg = transactionSnapshotRepository.findByRequestId("${request.requestId}-CREDIT")
            assertThat(destinationLeg).isNotNull
            assertThat(destinationLeg!!.type).isEqualTo(TransactionType.CREDIT)
            assertThat(destinationLeg.operationType).isEqualTo(OperationType.TRANSFER)
            assertThat(destinationLeg.status).isEqualTo(TransactionStatus.COMPLETED)
            assertThat(destinationLeg.amount).isEqualByComparingTo(BigDecimal("2000"))
            assertThat(destinationLeg.accountId).isEqualTo(mainAccount.id)

            assertThat(balanceService.getGoalAccountBalance(goalAccount.id)).isEqualByComparingTo(BigDecimal("3000"))
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("7000"))
        }
    }

    @Nested
    inner class UnhappyTests {
        @Test
        fun `Given a transfer whose credit leg collides on requestId When the transfer runs Then a constraint violation rolls back the debit leg too`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount =
                mainAccountService.create(
                    generateMainAccountCreationRequest(
                        customerId = customerId,
                        amount = BigDecimal("10000"),
                    ),
                )
            val goalAccount =
                goalAccountService.create(
                    generateGoalAccountCreationRequest(
                        customerId = customerId,
                        mainAccountId = mainAccount.id,
                    ),
                )
            val request =
                generateTransferRequest(
                    customerId = customerId,
                    sourceAccountId = mainAccount.id,
                    destinationAccountId = goalAccount.id,
                    amount = BigDecimal("2500"),
                )
            transactionSnapshotRepository.save(
                TransactionSnapshot(
                    id = UUID.randomUUID(),
                    type = TransactionType.CREDIT,
                    accountId = goalAccount.id,
                    amount = BigDecimal("1"),
                    operationType = OperationType.DEPOSIT,
                    status = TransactionStatus.COMPLETED,
                    requestId = "${request.requestId}-CREDIT",
                    timestamp = TestFixtures.TIMESTAMP,
                ),
            )

            // When
            val thrown = assertThrows<DataIntegrityViolationException> { transferService.transfer(request) }

            // Then
            assertThat(thrown).isNotNull
            assertThat(transactionSnapshotRepository.findByRequestId(request.requestId)).isNull()
            val seededCreditLeg = transactionSnapshotRepository.findByRequestId("${request.requestId}-CREDIT")
            assertThat(seededCreditLeg?.operationType).isEqualTo(OperationType.DEPOSIT)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("10000"))
            assertThat(balanceService.getGoalAccountBalance(goalAccount.id)).isEqualByComparingTo(BigDecimal("1"))
        }

        @Test
        fun `Given two concurrent transfers exceeding the source balance When both are executed Then only one succeeds and money is not created`() {
            // Given
            val customerId = generateCustomerId()
            `Arrange customer in db`(customerId, TestFixtures.TIMESTAMP)
            val mainAccount =
                mainAccountService.create(
                    generateMainAccountCreationRequest(
                        customerId = customerId,
                        amount = BigDecimal("100"),
                    ),
                )
            val goalAccount =
                goalAccountService.create(
                    generateGoalAccountCreationRequest(
                        customerId = customerId,
                        mainAccountId = mainAccount.id,
                    ),
                )
            val first =
                generateTransferRequest(
                    customerId = customerId,
                    sourceAccountId = mainAccount.id,
                    destinationAccountId = goalAccount.id,
                    amount = BigDecimal("80"),
                )
            val second =
                generateTransferRequest(
                    customerId = customerId,
                    sourceAccountId = mainAccount.id,
                    destinationAccountId = goalAccount.id,
                    amount = BigDecimal("80"),
                )
            val startLatch = CountDownLatch(1)
            val executor = Executors.newFixedThreadPool(2)

            // When
            val firstOutcome =
                executor.submit<TransferOutcome> {
                    `Transfer in its own transaction`(first, startLatch)
                }
            val secondOutcome =
                executor.submit<TransferOutcome> {
                    `Transfer in its own transaction`(second, startLatch)
                }
            startLatch.countDown()
            val firstResult = firstOutcome.get(10, TimeUnit.SECONDS)
            val secondResult = secondOutcome.get(10, TimeUnit.SECONDS)
            executor.shutdown()

            // Then
            val succeeded = listOf(firstResult, secondResult).count { it is TransferOutcome.Completed }
            assertThat(succeeded).isEqualTo(1)
            assertThat(balanceService.getMainAccountBalance(mainAccount.id)).isEqualByComparingTo(BigDecimal("20"))
            assertThat(balanceService.getGoalAccountBalance(goalAccount.id)).isEqualByComparingTo(BigDecimal("80"))
            assertThat(transactionSnapshotRepository.findAllByAccountId(mainAccount.id))
                .filteredOn { it.operationType == OperationType.TRANSFER }
                .hasSize(1)
        }
    }

    private fun `Transfer in its own transaction`(
        request: TransferRequest,
        startLatch: CountDownLatch,
    ): TransferOutcome {
        startLatch.await()
        val transactionTemplate =
            TransactionTemplate(transactionManager).apply {
                propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
            }
        return try {
            transactionTemplate.execute { transferService.transfer(request) }
            TransferOutcome.Completed
        } catch (exception: ValidationException) {
            TransferOutcome.Rejected
        }
    }

    private sealed interface TransferOutcome {
        data object Completed : TransferOutcome

        data object Rejected : TransferOutcome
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
