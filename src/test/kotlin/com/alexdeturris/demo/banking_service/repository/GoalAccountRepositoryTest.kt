package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.listener.MainAccountEntityListener
import com.alexdeturris.demo.banking_service.util.TestFixtures
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import

@DataJpaTest
@Import(MainAccountEntityListener::class)
class GoalAccountRepositoryTest {
    private val accountNumberGenerator = AccountNumberGenerator()

    @Autowired
    private lateinit var goalAccountRepository: GoalAccountRepository

    @Autowired
    private lateinit var mainAccountRepository: MainAccountRepository

    @Autowired
    private lateinit var customerRepository: CustomerRepository

    @Test
    fun `Given goal accounts under a main account When counting by main account and status Then only active accounts are counted`() {
        // Given
        val request = generateMainAccountCreationRequest()
        `Arrange customer in db`(request.customerId)
        val mainAccount = mainAccountRepository.save(MainAccountEntity.from(request, TIMESTAMP, accountNumberGenerator.generate()))
        val activeGoal =
            goalAccountRepository.save(
                TestFixtures.generateGoalAccountEntity(
                    request = generateGoalAccountCreationRequest(mainAccountId = mainAccount.id),
                    status = AccountStatus.ACTIVE,
                ),
            )
        val closedGoal =
            goalAccountRepository.save(
                TestFixtures.generateGoalAccountEntity(
                    request = generateGoalAccountCreationRequest(mainAccountId = mainAccount.id),
                    status = AccountStatus.CLOSED,
                ),
            )

        // When
        val result = goalAccountRepository.countByMainAccountIdAndStatus(mainAccount.id, AccountStatus.ACTIVE)

        // Then
        assertThat(result).isEqualTo(1)
        assertThat(activeGoal.id).isNotEqualTo(closedGoal.id)
    }

    @Test
    fun `Given goal accounts under a customer When finding all by customer id Then all goal accounts are returned`() {
        // Given
        val request = generateMainAccountCreationRequest()
        `Arrange customer in db`(request.customerId)
        val mainAccount = mainAccountRepository.save(MainAccountEntity.from(request, TIMESTAMP, accountNumberGenerator.generate()))
        val firstGoal =
            goalAccountRepository.save(
                TestFixtures.generateGoalAccountEntity(
                    request = generateGoalAccountCreationRequest(customerId = request.customerId, mainAccountId = mainAccount.id),
                ),
            )
        val secondGoal =
            goalAccountRepository.save(
                TestFixtures.generateGoalAccountEntity(
                    request = generateGoalAccountCreationRequest(customerId = request.customerId, mainAccountId = mainAccount.id),
                ),
            )

        // When
        val result = goalAccountRepository.findAllByCustomerId(request.customerId)

        // Then
        assertThat(result).hasSize(2)
        assertThat(result.map { it.id }).containsExactlyInAnyOrder(firstGoal.id, secondGoal.id)
    }

    @Test
    fun `Given a persisted goal account When finding by request id Then the entity is returned`() {
        // Given
        val request = generateMainAccountCreationRequest()
        `Arrange customer in db`(request.customerId)
        val mainAccount = mainAccountRepository.save(MainAccountEntity.from(request, TIMESTAMP, accountNumberGenerator.generate()))
        val goalRequest = generateGoalAccountCreationRequest(mainAccountId = mainAccount.id)
        goalAccountRepository.save(TestFixtures.generateGoalAccountEntity(request = goalRequest))

        // When
        val result = goalAccountRepository.findByRequestId(goalRequest.requestId)

        // Then
        assertThat(result).isNotNull
        assertThat(result!!.requestId).isEqualTo(goalRequest.requestId)
        assertThat(result.mainAccountId).isEqualTo(mainAccount.id)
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
