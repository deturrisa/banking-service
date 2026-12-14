package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.AccountTypeResolver
import com.alexdeturris.demo.banking_service.config.CurrencyProperties
import com.alexdeturris.demo.banking_service.config.GoalAccountProperties
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.ResolvedAccount
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateCustomerId
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateDepositRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateTransferRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateWithdrawRequest
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.alexdeturris.demo.banking_service.util.maskCustomerId
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import java.math.BigDecimal
import java.util.Optional
import java.util.UUID

@UnitTest
class ValidationServiceTest {
    private val customerRepository: CustomerRepository = mock()

    private val mainAccountRepository: MainAccountRepository = mock()

    private val goalAccountRepository: GoalAccountRepository = mock()

    private val goalAccountProperties = GoalAccountProperties(limitPerMainAccount = 1)

    private val currencyProperties =
        CurrencyProperties(
            base = "PHP",
            mainAccountSupported = listOf("PHP"),
            goalAccountSupported = listOf("PHP", "HKD", "USD"),
        )

    private val balanceService: BalanceService = mock()

    private val accountResolver: AccountTypeResolver = mock()

    private val service = ValidationService(customerRepository, mainAccountRepository, goalAccountRepository, goalAccountProperties, currencyProperties, balanceService, accountResolver)

    @Test
    fun `Given an existing customer without a main account When main account creation request is sent Then no exception is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateMainAccountCreationRequest(customerId = customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(mainAccountRepository.existsByCustomerId(customerId)).thenReturn(false)

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given a customer that does not exist When main account creation request is sent Then exception thrown`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateMainAccountCreationRequest(customerId = customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(false)

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.CUSTOMER_NOT_FOUND.code)
        assertThat(thrown.message).contains(customerId.maskCustomerId()).doesNotContain(customerId)
        verify(mainAccountRepository, never()).existsByCustomerId(any())
    }

    @Test
    fun `Given a customer that already has a main account When request is sent Then creation is rejected`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateMainAccountCreationRequest(customerId = customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(mainAccountRepository.existsByCustomerId(customerId)).thenReturn(true)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.CUSTOMER_ALREADY_HAS_MAIN_ACCOUNT.code)
        assertThat(thrown.message).contains(customerId.maskCustomerId()).doesNotContain(customerId)
    }

    @Test
    fun `Given an existing customer owning the parent main account below the goal account limit When goal account creation request is sent Then no exception is thrown`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val ownedAccountRequest = generateMainAccountCreationRequest(customerId = request.customerId)
        val ownedAccount = generateMainAccountEntity(ownedAccountRequest)
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(ownedAccount))
        whenever(goalAccountRepository.countByMainAccountIdAndStatus(request.mainAccountId, AccountStatus.ACTIVE)).thenReturn(0)

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given a parent main account that does not exist When goal account creation request is sent Then exception thrown`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.empty())

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code)
        assertThat(thrown.message).contains(request.mainAccountId.toString())
    }

    @Test
    fun `Given a parent main account that belongs to a different customer When goal account creation request is sent Then exception thrown`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val foreignAccount = generateMainAccountEntity()
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(foreignAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code)
        assertThat(thrown.message)
            .contains(foreignAccount.id.toString(), request.customerId.maskCustomerId())
            .doesNotContain(request.customerId)
    }

    @Test
    fun `Given the goal account limit for the main account is reached When goal account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateGoalAccountCreationRequest()
        val ownedAccountRequest = generateMainAccountCreationRequest(customerId = request.customerId)
        val ownedAccount = generateMainAccountEntity(ownedAccountRequest)
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(ownedAccount))
        whenever(goalAccountRepository.countByMainAccountIdAndStatus(request.mainAccountId, AccountStatus.ACTIVE)).thenReturn(1)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.GOAL_ACCOUNT_LIMIT_REACHED.code)
        assertThat(thrown.message).contains(request.mainAccountId.toString())
    }

    @Test
    fun `Given insufficient funds in the parent main account When goal account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("10000"))
        val ownedAccountRequest = generateMainAccountCreationRequest(customerId = request.customerId)
        val ownedAccount = generateMainAccountEntity(ownedAccountRequest)
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(ownedAccount))
        whenever(goalAccountRepository.countByMainAccountIdAndStatus(request.mainAccountId, AccountStatus.ACTIVE)).thenReturn(0)
        whenever(balanceService.getMainAccountBalance(request.mainAccountId)).thenReturn(BigDecimal("500"))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS.code)
        assertThat(thrown.message).contains(request.mainAccountId.toString())
    }

    @Test
    fun `Given a negative initial balance When goal account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("-100"))
        val ownedAccountRequest = generateMainAccountCreationRequest(customerId = request.customerId)
        val ownedAccount = generateMainAccountEntity(ownedAccountRequest)
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(ownedAccount))
        whenever(goalAccountRepository.countByMainAccountIdAndStatus(request.mainAccountId, AccountStatus.ACTIVE)).thenReturn(0)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_INITIAL_BALANCE.code)
        assertThat(thrown.message).contains("-100")
        verify(balanceService, never()).getMainAccountBalance(any())
    }

    @Test
    fun `Given sufficient funds in the parent main account When goal account creation request is sent Then no exception is thrown`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("500"))
        val ownedAccountRequest = generateMainAccountCreationRequest(customerId = request.customerId)
        val ownedAccount = generateMainAccountEntity(ownedAccountRequest)
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)
        whenever(mainAccountRepository.findById(request.mainAccountId)).thenReturn(Optional.of(ownedAccount))
        whenever(goalAccountRepository.countByMainAccountIdAndStatus(request.mainAccountId, AccountStatus.ACTIVE)).thenReturn(0)
        whenever(balanceService.getMainAccountBalance(request.mainAccountId)).thenReturn(BigDecimal("500"))

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given an account name exceeding 25 characters When goal account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateGoalAccountCreationRequest(name = "a".repeat(26))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
        assertThat(thrown.message).contains("25")
        verify(customerRepository, never()).existsById(any())
    }

    @Test
    fun `Given a denomination not supported for goal accounts When goal account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateGoalAccountCreationRequest(denomination = "EUR")

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.UNSUPPORTED_CURRENCY.code)
        assertThat(thrown.message).contains("EUR")
        verify(customerRepository, never()).existsById(any())
    }

    @Test
    fun `Given a denomination not supported for main accounts When main account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateMainAccountCreationRequest(denomination = "USD")

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.UNSUPPORTED_CURRENCY.code)
        assertThat(thrown.message).contains("USD")
        verify(customerRepository, never()).existsById(any())
    }

    @Test
    fun `Given a negative initial amount When main account creation request is sent Then creation is rejected`() {
        // Given
        val request = generateMainAccountCreationRequest(amount = BigDecimal("-10000"))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_INITIAL_BALANCE.code)
        assertThat(thrown.message).contains("-10000")
    }

    @Test
    fun `Given a zero initial amount When main account creation request is sent Then no exception is thrown`() {
        // Given
        val request = generateMainAccountCreationRequest(amount = BigDecimal.ZERO)
        whenever(customerRepository.existsById(request.customerId)).thenReturn(true)

        // When
        service.validate(request)

        // Then
        verify(mainAccountRepository).existsByCustomerId(request.customerId)
    }

    @Test
    fun `Given a closed main account When ownership validation is requested Then exception thrown`() {
        // Given
        val customerId = generateCustomerId()
        val closedAccountRequest = generateMainAccountCreationRequest(customerId = customerId)
        val closedAccount =
            generateMainAccountEntity(
                closedAccountRequest,
                status = AccountStatus.CLOSED,
            )
        whenever(mainAccountRepository.findById(closedAccount.id)).thenReturn(Optional.of(closedAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validateMainAccountOwnership(closedAccount.id, customerId) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_ACTIVE.code)
    }

    @Test
    fun `Given a closed goal account When close validation is requested Then a goal account not active error is thrown`() {
        // Given
        val closedGoalAccount = generateGoalAccountEntity(status = AccountStatus.CLOSED)
        val request = generateGoalAccountCloseRequest(goalAccountId = closedGoalAccount.id, customerId = closedGoalAccount.customerId)
        whenever(goalAccountRepository.findById(closedGoalAccount.id)).thenReturn(Optional.of(closedGoalAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.GOAL_ACCOUNT_NOT_ACTIVE.code)
    }

    @Test
    fun `Given a main account that does not exist When deposit request is sent Then record not found error is thrown`() {
        // Given
        val request = generateDepositRequest()
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.empty())

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code)
        assertThat(thrown.message).contains(request.accountId.toString())
    }

    @Test
    fun `Given a closed main account When deposit request is sent Then main account not active error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val closedAccount =
            generateMainAccountEntity(
                generateMainAccountCreationRequest(customerId = customerId),
                status = AccountStatus.CLOSED,
            )
        val request = generateDepositRequest(accountId = closedAccount.id, customerId = customerId)
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(closedAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_ACTIVE.code)
    }

    @Test
    fun `Given a main account owned by another customer When deposit request is sent Then ownership error is thrown`() {
        // Given
        val request = generateDepositRequest()
        val foreignAccount = generateMainAccountEntity(generateMainAccountCreationRequest())
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(foreignAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code)
        assertThat(thrown.message)
            .contains(foreignAccount.id.toString(), request.customerId.maskCustomerId())
            .doesNotContain(request.customerId)
    }

    @Test
    fun `Given a zero deposit amount When deposit request is sent Then invalid field error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateDepositRequest(accountId = ownedAccount.id, customerId = customerId, amount = BigDecimal.ZERO)
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(ownedAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
    }

    @Test
    fun `Given a negative deposit amount When deposit request is sent Then invalid field error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateDepositRequest(accountId = ownedAccount.id, customerId = customerId, amount = BigDecimal("-1"))
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(ownedAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
    }

    @Test
    fun `Given an active main account owned by the customer and a positive amount When deposit request is sent Then no exception is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateDepositRequest(accountId = ownedAccount.id, customerId = customerId)
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(ownedAccount))

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given a main account that does not exist When withdraw request is sent Then record not found error is thrown`() {
        // Given
        val request = generateWithdrawRequest()
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.empty())

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code)
        assertThat(thrown.message).contains(request.accountId.toString())
    }

    @Test
    fun `Given a closed main account When withdraw request is sent Then main account not active error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val closedAccount =
            generateMainAccountEntity(
                generateMainAccountCreationRequest(customerId = customerId),
                status = AccountStatus.CLOSED,
            )
        val request = generateWithdrawRequest(accountId = closedAccount.id, customerId = customerId)
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(closedAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_NOT_ACTIVE.code)
    }

    @Test
    fun `Given a main account owned by another customer When withdraw request is sent Then ownership error is thrown`() {
        // Given
        val request = generateWithdrawRequest()
        val foreignAccount = generateMainAccountEntity(generateMainAccountCreationRequest())
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(foreignAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code)
        assertThat(thrown.message)
            .contains(foreignAccount.id.toString(), request.customerId.maskCustomerId())
            .doesNotContain(request.customerId)
    }

    @Test
    fun `Given a zero withdraw amount When withdraw request is sent Then invalid field error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateWithdrawRequest(accountId = ownedAccount.id, customerId = customerId, amount = BigDecimal.ZERO)
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(ownedAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
    }

    @Test
    fun `Given a negative withdraw amount When withdraw request is sent Then invalid field error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateWithdrawRequest(accountId = ownedAccount.id, customerId = customerId, amount = BigDecimal("-1"))
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(ownedAccount))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
    }

    @Test
    fun `Given a withdraw amount exceeding the main account balance When withdraw request is sent Then insufficient funds error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateWithdrawRequest(accountId = ownedAccount.id, customerId = customerId, amount = BigDecimal("15000"))
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(ownedAccount))
        whenever(balanceService.getMainAccountBalance(ownedAccount.id)).thenReturn(BigDecimal("10000"))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS.code)
        assertThat(thrown.message).contains(ownedAccount.id.toString())
    }

    @Test
    fun `Given an active main account owned by the customer with sufficient balance When withdraw request is sent Then no exception is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val ownedAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateWithdrawRequest(accountId = ownedAccount.id, customerId = customerId, amount = BigDecimal("5000"))
        whenever(mainAccountRepository.findById(request.accountId)).thenReturn(Optional.of(ownedAccount))
        whenever(balanceService.getMainAccountBalance(ownedAccount.id)).thenReturn(BigDecimal("10000"))

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given an active main account and an active goal account owned by the customer with sufficient balance When a transfer request is sent Then no exception is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val goalAccount = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id))
        val request =
            generateTransferRequest(
                customerId = customerId,
                sourceAccountId = mainAccount.id,
                destinationAccountId = goalAccount.id,
                amount = BigDecimal("1000"),
            )
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(accountResolver.resolve(mainAccount.id)).thenReturn(ResolvedAccount.Main(mainAccount))
        whenever(accountResolver.resolve(goalAccount.id)).thenReturn(ResolvedAccount.Goal(goalAccount))
        whenever(balanceService.getMainAccountBalance(mainAccount.id)).thenReturn(BigDecimal("10000"))

        // When / Then
        assertDoesNotThrow { service.validate(request) }
    }

    @Test
    fun `Given a transfer amount exceeding the source main account balance When a transfer request is sent Then insufficient funds error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val goalAccount = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id))
        val request =
            generateTransferRequest(
                customerId = customerId,
                sourceAccountId = mainAccount.id,
                destinationAccountId = goalAccount.id,
                amount = BigDecimal("1000"),
            )
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(accountResolver.resolve(mainAccount.id)).thenReturn(ResolvedAccount.Main(mainAccount))
        whenever(accountResolver.resolve(goalAccount.id)).thenReturn(ResolvedAccount.Goal(goalAccount))
        whenever(balanceService.getMainAccountBalance(mainAccount.id)).thenReturn(BigDecimal("500"))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INSUFFICIENT_FUNDS.code)
        assertThat(thrown.message).contains(mainAccount.id.toString())
    }

    @Test
    fun `Given a transfer where the source and destination are the same account When a transfer request is sent Then invalid field error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val accountId = UUID.randomUUID()
        val request =
            generateTransferRequest(
                customerId = customerId,
                sourceAccountId = accountId,
                destinationAccountId = accountId,
            )
        whenever(customerRepository.existsById(customerId)).thenReturn(true)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
    }

    @Test
    fun `Given a transfer with an amount that is not positive When a transfer request is sent Then invalid field error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateTransferRequest(customerId = customerId, amount = BigDecimal.ZERO)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.INVALID_FIELD.code)
    }

    @Test
    fun `Given a transfer with a source account that does not exist When a transfer request is sent Then account not found error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val request = generateTransferRequest(customerId = customerId)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(accountResolver.resolve(request.sourceAccountId)).thenReturn(null)

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.ACCOUNT_NOT_FOUND.code)
        assertThat(thrown.message).contains(request.sourceAccountId.toString())
    }

    @Test
    fun `Given a transfer with a destination account that does not exist When a transfer request is sent Then account not found error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val request = generateTransferRequest(customerId = customerId, sourceAccountId = mainAccount.id)
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(accountResolver.resolve(mainAccount.id)).thenReturn(ResolvedAccount.Main(mainAccount))
        whenever(balanceService.getMainAccountBalance(mainAccount.id)).thenReturn(BigDecimal("10000"))
        whenever(accountResolver.resolve(request.destinationAccountId)).thenReturn(null)

        // When
        val thrown = assertThrows<RecordDoesNotExistException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.ACCOUNT_NOT_FOUND.code)
        assertThat(thrown.message).contains(request.destinationAccountId.toString())
    }

    @Test
    fun `Given a transfer from a main account owned by another customer When a transfer request is sent Then invalid ownership error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val otherCustomerMainAccount = generateMainAccountEntity(generateMainAccountCreationRequest())
        val goalAccount = generateGoalAccountEntity(generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = otherCustomerMainAccount.id))
        val request =
            generateTransferRequest(
                customerId = customerId,
                sourceAccountId = otherCustomerMainAccount.id,
                destinationAccountId = goalAccount.id,
            )
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(accountResolver.resolve(otherCustomerMainAccount.id)).thenReturn(ResolvedAccount.Main(otherCustomerMainAccount))
        whenever(balanceService.getMainAccountBalance(otherCustomerMainAccount.id)).thenReturn(BigDecimal("10000"))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code)
        assertThat(thrown.message).contains(otherCustomerMainAccount.id.toString())
    }

    @Test
    fun `Given a transfer to a closed goal account When a transfer request is sent Then goal account not active error is thrown`() {
        // Given
        val customerId = generateCustomerId()
        val mainAccount = generateMainAccountEntity(generateMainAccountCreationRequest(customerId = customerId))
        val closedGoalAccount =
            generateGoalAccountEntity(
                generateGoalAccountCreationRequest(customerId = customerId, mainAccountId = mainAccount.id),
                status = AccountStatus.CLOSED,
            )
        val request =
            generateTransferRequest(
                customerId = customerId,
                sourceAccountId = mainAccount.id,
                destinationAccountId = closedGoalAccount.id,
            )
        whenever(customerRepository.existsById(customerId)).thenReturn(true)
        whenever(accountResolver.resolve(mainAccount.id)).thenReturn(ResolvedAccount.Main(mainAccount))
        whenever(accountResolver.resolve(closedGoalAccount.id)).thenReturn(ResolvedAccount.Goal(closedGoalAccount))
        whenever(balanceService.getMainAccountBalance(mainAccount.id)).thenReturn(BigDecimal("10000"))

        // When
        val thrown = assertThrows<ValidationException> { service.validate(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.GOAL_ACCOUNT_NOT_ACTIVE.code)
        assertThat(thrown.message).contains(closedGoalAccount.id.toString())
    }
}
