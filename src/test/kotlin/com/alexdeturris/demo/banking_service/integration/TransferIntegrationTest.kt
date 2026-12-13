package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.service.BalanceService
import com.alexdeturris.demo.banking_service.service.GoalAccountService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.service.TransferService
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest
class TransferIntegrationTest {
    @Autowired
    private lateinit var mainAccountService: MainAccountService

    @Autowired
    private lateinit var goalAccountService: GoalAccountService

    @Autowired
    private lateinit var transferService: TransferService

    @Autowired
    private lateinit var balanceService: BalanceService

    @Autowired
    private lateinit var transactionSnapshotRepository: TransactionSnapshotRepository

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Test
    @Transactional
    fun `Given main to goal When transfer runs Then balances move and two transfer legs are written`() {
        val customerId = generateCustomerId()
        arrangeCustomer(customerId)

        val main =
            mainAccountService.create(
                MainAccountCreationRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    denomination = "PHP",
                    clientTimestamp = Instant.now(),
                    amount = BigDecimal("1000"),
                ),
            )
        val goal =
            goalAccountService.create(
                GoalAccountCreationRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    mainAccountId = main.id,
                    name = "Holiday",
                    denomination = "PHP",
                    initialBalance = BigDecimal.ZERO,
                    clientTimestamp = Instant.now(),
                ),
            )

        val result =
            transferService.transfer(
                TransferRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    sourceAccountId = main.id,
                    destinationAccountId = goal.id,
                    amount = BigDecimal("250"),
                    clientTimestamp = Instant.now(),
                ),
            )

        assertThat(result.debit.type).isEqualTo(TransactionType.DEBIT)
        assertThat(result.credit.type).isEqualTo(TransactionType.CREDIT)
        assertThat(result.debit.operationType).isEqualTo(OperationType.TRANSFER)
        assertThat(balanceService.getMainAccountBalance(main.id)).isEqualByComparingTo("750")
        assertThat(balanceService.getGoalAccountBalance(goal.id)).isEqualByComparingTo("250")
    }

    @Test
    @Transactional
    fun `Given insufficient funds When transfer runs Then no transfer legs are written`() {
        val customerId = generateCustomerId()
        arrangeCustomer(customerId)

        val main =
            mainAccountService.create(
                MainAccountCreationRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    denomination = "PHP",
                    clientTimestamp = Instant.now(),
                    amount = BigDecimal("100"),
                ),
            )
        val goal =
            goalAccountService.create(
                GoalAccountCreationRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    mainAccountId = main.id,
                    name = "Rainy",
                    denomination = "PHP",
                    initialBalance = BigDecimal.ZERO,
                    clientTimestamp = Instant.now(),
                ),
            )

        val thrown =
            assertThrows<ValidationException> {
                transferService.transfer(
                    TransferRequest(
                        requestId = UUID.randomUUID().toString(),
                        customerId = customerId,
                        sourceAccountId = main.id,
                        destinationAccountId = goal.id,
                        amount = BigDecimal("500"),
                        clientTimestamp = Instant.now(),
                    ),
                )
            }

        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS.code)
        assertThat(transactionSnapshotRepository.findAll().none { it.operationType == OperationType.TRANSFER }).isTrue()
        assertThat(balanceService.getMainAccountBalance(main.id)).isEqualByComparingTo("100")
        assertThat(balanceService.getGoalAccountBalance(goal.id)).isEqualByComparingTo("0")
    }

    @Test
    fun `Given concurrent transfers from the same source When both run Then only one succeeds and balance never goes negative`() {
        val customerId = generateCustomerId()
        arrangeCustomer(customerId)

        val main =
            mainAccountService.create(
                MainAccountCreationRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    denomination = "PHP",
                    clientTimestamp = Instant.now(),
                    amount = BigDecimal("100"),
                ),
            )
        val goalA =
            goalAccountService.create(
                GoalAccountCreationRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    mainAccountId = main.id,
                    name = "A",
                    denomination = "PHP",
                    initialBalance = BigDecimal.ZERO,
                    clientTimestamp = Instant.now(),
                ),
            )
        val goalB =
            goalAccountService.create(
                GoalAccountCreationRequest(
                    requestId = UUID.randomUUID().toString(),
                    customerId = customerId,
                    mainAccountId = main.id,
                    name = "B",
                    denomination = "PHP",
                    initialBalance = BigDecimal.ZERO,
                    clientTimestamp = Instant.now(),
                ),
            )

        val executor = Executors.newFixedThreadPool(2)
        val tasks =
            listOf(
                Callable {
                    runCatching {
                        transferService.transfer(
                            TransferRequest(
                                requestId = UUID.randomUUID().toString(),
                                customerId = customerId,
                                sourceAccountId = main.id,
                                destinationAccountId = goalA.id,
                                amount = BigDecimal("80"),
                                clientTimestamp = Instant.now(),
                            ),
                        )
                    }
                },
                Callable {
                    runCatching {
                        transferService.transfer(
                            TransferRequest(
                                requestId = UUID.randomUUID().toString(),
                                customerId = customerId,
                                sourceAccountId = main.id,
                                destinationAccountId = goalB.id,
                                amount = BigDecimal("80"),
                                clientTimestamp = Instant.now(),
                            ),
                        )
                    }
                },
            )

        val results = executor.invokeAll(tasks).map { it.get(10, TimeUnit.SECONDS) }
        executor.shutdown()

        val successes = results.count { it.isSuccess }
        val failures = results.count { it.isFailure }
        assertThat(successes).isEqualTo(1)
        assertThat(failures).isEqualTo(1)
        assertThat(balanceService.getMainAccountBalance(main.id)).isGreaterThanOrEqualTo(BigDecimal.ZERO)
        assertThat(balanceService.getMainAccountBalance(main.id)).isEqualByComparingTo("20")
    }

    private fun arrangeCustomer(customerId: String) {
        customerRepository.save(
            CustomerEntity(
                id = customerId,
                name = "Transfer Integration Customer",
                createdAt = TestFixtures.TIMESTAMP,
                updatedAt = TestFixtures.TIMESTAMP,
            ),
        )
    }
}
