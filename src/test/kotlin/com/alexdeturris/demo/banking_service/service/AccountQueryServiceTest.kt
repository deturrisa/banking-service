package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.CustomerAccounts
import com.alexdeturris.demo.banking_service.model.GoalAccountResponse
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountEntity
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.doThrow
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.util.Optional

@UnitTest
class AccountQueryServiceTest {
    private val validationService: ValidationService = mock()

    private val balanceService: BalanceService = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val goalAccountRepository: GoalAccountRepository = mock()

    private val service: AccountQueryService by lazy {
        AccountQueryService(
            validationService = validationService,
            balanceService = balanceService,
            mainAccountRepository = mainAccountRepository,
            goalAccountRepository = goalAccountRepository,
        )
    }

    @Test
    fun `Given a customer with a main account and multiple goal accounts When getting the total balance Then the sum of all ledger-derived balances is returned`() {
        // Given
        val customerId = generateCustomerId()
        val mainAccountEntity = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val firstGoal = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccountEntity.id))
        val secondGoal = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccountEntity.id))
        whenever(mainAccountRepository.findByCustomerId(customerId)).thenReturn(mainAccountEntity)
        whenever(goalAccountRepository.findAllByCustomerId(customerId)).thenReturn(listOf(firstGoal, secondGoal))
        whenever(balanceService.getMainAccountBalance(mainAccountEntity.id)).thenReturn(BigDecimal("6000"))
        whenever(balanceService.getGoalAccountBalances(listOf(firstGoal.id, secondGoal.id)))
            .thenReturn(mapOf(firstGoal.id to BigDecimal("3000"), secondGoal.id to BigDecimal("2000")))

        // When
        val result = service.getTotalBalance(customerId)

        // Then
        assertThat(result).isEqualByComparingTo(BigDecimal("11000"))
        verify(validationService).validateCustomerExists(customerId)
        verify(balanceService).getMainAccountBalance(mainAccountEntity.id)
        verify(balanceService).getGoalAccountBalances(listOf(firstGoal.id, secondGoal.id))
        verify(balanceService, never()).getGoalAccountBalance(any())
    }

    @Test
    fun `Given a customer with no accounts When getting the total balance Then a zero balance is returned`() {
        // Given
        val customerId = generateCustomerId()
        whenever(mainAccountRepository.findByCustomerId(customerId)).thenReturn(null)
        whenever(goalAccountRepository.findAllByCustomerId(customerId)).thenReturn(emptyList())

        // When
        val result = service.getTotalBalance(customerId)

        // Then
        assertThat(result).isEqualByComparingTo(BigDecimal.ZERO)
        verify(validationService).validateCustomerExists(customerId)
        verify(balanceService, never()).getMainAccountBalance(any())
        verify(balanceService, never()).getGoalAccountBalance(any())
    }

    @Test
    fun `Given a non-existent customer When getting the total balance Then a customer not found error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val notFound = RecordDoesNotExistException(ErrorCode.CUSTOMER_NOT_FOUND.code, "missing")
        doThrow(notFound).whenever(validationService).validateCustomerExists(customerId)

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.getTotalBalance(customerId) }

        // Then
        assertThat(thrown).isSameAs(notFound)
        verify(mainAccountRepository, never()).findByCustomerId(any())
        verify(goalAccountRepository, never()).findAllByCustomerId(any())
    }

    @Test
    fun `Given a customer with a main account and goal accounts When getting accounts Then the combined response with the total balance is returned`() {
        // Given
        val customerId = generateCustomerId()
        val mainAccountEntity = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val firstGoal = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccountEntity.id))
        val secondGoal = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccountEntity.id))
        whenever(mainAccountRepository.findByCustomerId(customerId)).thenReturn(mainAccountEntity)
        whenever(goalAccountRepository.findAllByCustomerId(customerId)).thenReturn(listOf(firstGoal, secondGoal))
        whenever(balanceService.getMainAccountBalance(mainAccountEntity.id)).thenReturn(BigDecimal("6000"))
        whenever(balanceService.getGoalAccountBalances(listOf(firstGoal.id, secondGoal.id)))
            .thenReturn(mapOf(firstGoal.id to BigDecimal("3000"), secondGoal.id to BigDecimal("2000")))

        // When
        val result: CustomerAccounts = service.getAccounts(customerId)

        // Then
        assertThat(result.mainAccount.mainAccount.id).isEqualTo(mainAccountEntity.id)
        assertThat(result.mainAccount.balance).isEqualByComparingTo(BigDecimal("6000"))
        assertThat(result.goalAccounts.map { it.goalAccount.id }).containsExactlyInAnyOrder(firstGoal.id, secondGoal.id)
        assertThat(result.goalAccounts.map { it.balance }).containsExactlyInAnyOrder(BigDecimal("3000"), BigDecimal("2000"))
        assertThat(result.totalBalance).isEqualByComparingTo(BigDecimal("11000"))
    }

    @Test
    fun `Given a customer with a main account When getting the main account Then the account and its ledger-derived balance are returned`() {
        // Given
        val request = generateMainAccountCreationRequest()
        val entity = generateMainAccountEntity(request)
        whenever(mainAccountRepository.findByCustomerId(request.customerId)).thenReturn(entity)
        whenever(balanceService.getMainAccountBalance(entity.id)).thenReturn(BigDecimal("7500"))

        // When
        val result = service.getMainAccount(request.customerId)

        // Then
        assertThat(result.mainAccount.id).isEqualTo(entity.id)
        assertThat(result.mainAccount.customerId).isEqualTo(request.customerId)
        assertThat(result.balance).isEqualByComparingTo(BigDecimal("7500"))
        verify(balanceService).getMainAccountBalance(entity.id)
    }

    @Test
    fun `Given a customer without a main account When getting the main account Then a main account not found error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        whenever(mainAccountRepository.findByCustomerId(customerId)).thenReturn(null)

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.getMainAccount(customerId) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code)
        verify(balanceService, never()).getMainAccountBalance(any())
    }

    @Test
    fun `Given a customer with goal accounts When getting all goal accounts Then every goal account with its balance is returned`() {
        // Given
        val customerId = generateCustomerId()
        val firstGoal = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId))
        val secondGoal = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId))
        whenever(goalAccountRepository.findAllByCustomerId(customerId)).thenReturn(listOf(firstGoal, secondGoal))
        whenever(balanceService.getGoalAccountBalances(listOf(firstGoal.id, secondGoal.id)))
            .thenReturn(mapOf(firstGoal.id to BigDecimal("3000"), secondGoal.id to BigDecimal("2000")))

        // When
        val result = service.getGoalAccounts(customerId)

        // Then
        assertThat(result).hasSize(2)
        assertThat(result.map { it.goalAccount.id }).containsExactlyInAnyOrder(firstGoal.id, secondGoal.id)
        assertThat(result.map { it.balance }).containsExactlyInAnyOrder(BigDecimal("3000"), BigDecimal("2000"))
        assertThat(result).allMatch { it.goalAccount.customerId == customerId }
        verify(balanceService).getGoalAccountBalances(listOf(firstGoal.id, secondGoal.id))
        verify(balanceService, never()).getGoalAccountBalance(any())
    }

    @Test
    fun `Given a goal account owned by the customer When getting the individual goal account Then the goal account with its balance is returned`() {
        // Given
        val goalAccount = generateGoalAccountEntity()
        whenever(goalAccountRepository.findById(goalAccount.id)).thenReturn(Optional.of(goalAccount))
        whenever(balanceService.getGoalAccountBalance(goalAccount.id)).thenReturn(BigDecimal("3000"))

        // When
        val result = service.getGoalAccount(goalAccount.customerId, goalAccount.id)

        // Then
        assertThat(result.goalAccount.id).isEqualTo(goalAccount.id)
        assertThat(result.goalAccount.customerId).isEqualTo(goalAccount.customerId)
        assertThat(result.balance).isEqualByComparingTo(BigDecimal("3000"))
        verify(validationService).validateGoalAccountOwnership(goalAccount, goalAccount.customerId)
    }

    @Test
    fun `Given a non-existent goal account When getting the individual goal account Then a goal account not found error is thrown`() {
        // Given
        val goalAccountId = java.util.UUID.randomUUID()
        whenever(goalAccountRepository.findById(goalAccountId)).thenReturn(Optional.empty())

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.getGoalAccount(generateCustomerId(), goalAccountId) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.GOAL_ACCOUNT_NOT_FOUND.code)
        verify(balanceService, never()).getGoalAccountBalance(any())
    }

    @Test
    fun `Given a goal account owned by another customer When getting the individual goal account Then an ownership error is thrown`() {
        // Given
        val goalAccount = generateGoalAccountEntity()
        val otherCustomerId = generateCustomerId()
        val ownershipFailure = ValidationException(ErrorCode.GOAL_ACCOUNT_INVALID_OWNERSHIP.code, "not owned")
        whenever(goalAccountRepository.findById(goalAccount.id)).thenReturn(Optional.of(goalAccount))
        doThrow(ownershipFailure).whenever(validationService).validateGoalAccountOwnership(goalAccount, otherCustomerId)

        // When
        val thrown = assertThrows<ValidationException> { service.getGoalAccount(otherCustomerId, goalAccount.id) }

        // Then
        assertThat(thrown).isSameAs(ownershipFailure)
        verify(balanceService, never()).getGoalAccountBalance(any())
    }

    @Test
    fun `Given a customer with no goal accounts When getting all goal accounts Then an empty list is returned`() {
        // Given
        val customerId = generateCustomerId()
        whenever(goalAccountRepository.findAllByCustomerId(customerId)).thenReturn(emptyList())

        // When
        val result: List<GoalAccountResponse> = service.getGoalAccounts(customerId)

        // Then
        assertThat(result).isEmpty()
    }
}
