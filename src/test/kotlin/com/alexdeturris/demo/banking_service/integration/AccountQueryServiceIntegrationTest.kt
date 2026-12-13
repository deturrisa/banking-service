package com.alexdeturris.demo.banking_service.integration

import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.service.AccountQueryService
import com.alexdeturris.demo.banking_service.service.GoalAccountService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.math.BigDecimal

@SpringBootTest
class AccountQueryServiceIntegrationTest {
    @Autowired
    private lateinit var accountQueryService: AccountQueryService

    @Autowired
    private lateinit var mainAccountService: MainAccountService

    @Autowired
    private lateinit var goalAccountService: GoalAccountService

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Test
    fun `Given a customer with a main account and goal accounts When getting accounts Then the combined response with the total balance is returned`() {
        // Given
        val customerId = generateCustomerId()
        `Arrange customer in db`(customerId)
        val mainAccount =
            mainAccountService.create(
                generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")),
            )
        val firstGoal =
            goalAccountService.create(
                generateGoalAccountCreationRequest(
                    customerId = customerId,
                    mainAccountId = mainAccount.id,
                    initialBalance = BigDecimal("3000"),
                ),
            )
        val secondGoal =
            goalAccountService.create(
                generateGoalAccountCreationRequest(
                    customerId = customerId,
                    mainAccountId = mainAccount.id,
                    initialBalance = BigDecimal("2000"),
                ),
            )

        // When
        val result = accountQueryService.getAccounts(customerId)

        // Then
        assertThat(result.mainAccount.mainAccount.id).isEqualTo(mainAccount.id)
        assertThat(result.mainAccount.balance).isEqualByComparingTo(BigDecimal("5000.00"))
        assertThat(result.goalAccounts.map { it.goalAccount.id }).containsExactlyInAnyOrder(firstGoal.id, secondGoal.id)
        assertThat(result.goalAccounts.map { it.balance }).containsExactlyInAnyOrder(BigDecimal("3000.00"), BigDecimal("2000.00"))
        assertThat(result.totalBalance).isEqualByComparingTo(BigDecimal("10000.00"))
    }

    @Test
    fun `Given a customer with a main account and goal accounts When getting the total balance Then the sum of all balances derived from transaction snapshots is returned`() {
        // Given
        val customerId = generateCustomerId()
        `Arrange customer in db`(customerId)
        val mainAccount =
            mainAccountService.create(
                generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")),
            )
        goalAccountService.create(
            generateGoalAccountCreationRequest(
                customerId = customerId,
                mainAccountId = mainAccount.id,
                initialBalance = BigDecimal("3000"),
            ),
        )
        goalAccountService.create(
            generateGoalAccountCreationRequest(
                customerId = customerId,
                mainAccountId = mainAccount.id,
                initialBalance = BigDecimal("2000"),
            ),
        )

        // When
        val result = accountQueryService.getTotalBalance(customerId)

        // Then
        assertThat(result).isEqualByComparingTo(BigDecimal("10000.00"))
    }

    @Test
    fun `Given a customer with a funded main account When getting the main account Then the account with its balance derived from transaction snapshots is returned`() {
        // Given
        val customerId = generateCustomerId()
        `Arrange customer in db`(customerId)
        val mainAccount =
            mainAccountService.create(
                generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")),
            )
        goalAccountService.create(
            generateGoalAccountCreationRequest(
                customerId = customerId,
                mainAccountId = mainAccount.id,
                initialBalance = BigDecimal("4000"),
            ),
        )

        // When
        val result = accountQueryService.getMainAccount(customerId)

        // Then
        assertThat(result.mainAccount.id).isEqualTo(mainAccount.id)
        assertThat(result.balance).isEqualByComparingTo(BigDecimal("6000.00"))
    }

    @Test
    fun `Given a customer with goal accounts When getting all goal accounts Then every goal account with its balance is returned`() {
        // Given
        val customerId = generateCustomerId()
        `Arrange customer in db`(customerId)
        val mainAccount =
            mainAccountService.create(
                generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")),
            )
        goalAccountService.create(
            generateGoalAccountCreationRequest(
                customerId = customerId,
                mainAccountId = mainAccount.id,
                initialBalance = BigDecimal("3000"),
            ),
        )
        goalAccountService.create(
            generateGoalAccountCreationRequest(
                customerId = customerId,
                mainAccountId = mainAccount.id,
                initialBalance = BigDecimal("2000"),
            ),
        )

        // When
        val result = accountQueryService.getGoalAccounts(customerId)

        // Then
        assertThat(result).hasSize(2)
        assertThat(result).allMatch { it.goalAccount.customerId == customerId }
        assertThat(result.map { it.balance }).containsExactlyInAnyOrder(BigDecimal("3000.00"), BigDecimal("2000.00"))
    }

    @Test
    fun `Given a goal account owned by the customer When getting the individual goal account Then the goal account with its balance is returned`() {
        // Given
        val customerId = generateCustomerId()
        `Arrange customer in db`(customerId)
        val mainAccount =
            mainAccountService.create(
                generateMainAccountCreationRequest(customerId = customerId, amount = BigDecimal("10000")),
            )
        val goalAccount =
            goalAccountService.create(
                generateGoalAccountCreationRequest(
                    customerId = customerId,
                    mainAccountId = mainAccount.id,
                    name = "Emergency Fund",
                    initialBalance = BigDecimal("3000"),
                ),
            )

        // When
        val result = accountQueryService.getGoalAccount(customerId, goalAccount.id)

        // Then
        assertThat(result.goalAccount.id).isEqualTo(goalAccount.id)
        assertThat(result.goalAccount.customerId).isEqualTo(customerId)
        assertThat(result.goalAccount.name).isEqualTo("Emergency Fund")
        assertThat(result.balance).isEqualByComparingTo(BigDecimal("3000.00"))
    }

    private fun `Arrange customer in db`(customerId: String) {
        customerRepository.save(
            CustomerEntity(
                id = customerId,
                name = "Integration Test Customer",
                createdAt = TIMESTAMP,
                updatedAt = TIMESTAMP,
            ),
        )
    }
}
