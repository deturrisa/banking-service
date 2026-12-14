package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.component.AccountTypeResolver
import com.alexdeturris.demo.banking_service.config.CurrencyProperties
import com.alexdeturris.demo.banking_service.config.GoalAccountProperties
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.AccountCreationRequest
import com.alexdeturris.demo.banking_service.model.DepositRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.ResolvedAccount
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.model.WithdrawRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.maskCustomerId
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
class ValidationService(
    private val customerRepository: CustomerRepository,
    private val mainAccountRepository: MainAccountRepository,
    private val goalAccountRepository: GoalAccountRepository,
    private val goalAccountProperties: GoalAccountProperties,
    private val currencyProperties: CurrencyProperties,
    private val balanceService: BalanceService,
    private val accountResolver: AccountTypeResolver,
) {
    fun validate(request: MainAccountCreationRequest): Unit =
        with(request) {
            validateDenominationSupported(currencyProperties.mainAccountSupported)
            validateInitialAmountNotNegative()
            validateCustomerExists(customerId)
            validateCustomerHasNoMainAccount()
        }

    fun validate(request: GoalAccountCreationRequest): Unit =
        with(request) {
            validateAccountNameLength()
            validateDenominationSupported(currencyProperties.goalAccountSupported)
            validateCustomerExists(customerId)
            validateMainAccountOwnershipForGoalAccount()
            validateGoalAccountLimitNotReached()
            validateSufficientFunds()
        }

    fun validate(request: GoalAccountCloseRequest): Unit =
        with(request) {
            val goalAccount = findGoalAccount(goalAccountId)
            validateGoalAccountOwnership(goalAccount, customerId)
            validateGoalAccountActive(goalAccount)
            validateMainAccountActive(goalAccount.mainAccountId)
        }

    fun validate(request: DepositRequest): Unit =
        with(request) {
            validateMainAccountOwnership(accountId, customerId)
            validateAmountPositive()
        }

    fun validate(request: WithdrawRequest): Unit =
        with(request) {
            validateMainAccountOwnership(accountId, customerId)
            validateAmountPositive()
            validateMainAccountHasSufficientFunds(accountId, amount)
        }

    fun validate(request: TransferRequest): Unit =
        with(request) {
            validateCustomerExists(customerId)
            validateSourceAndDestinationAreDifferent()
            validateAmountPositive()
            val sourceAccount = resolveTransferAccount(sourceAccountId, customerId)
            validateSufficientFundsForSource(sourceAccount, amount)
            resolveTransferAccount(destinationAccountId, customerId)
        }

    private fun DepositRequest.validateAmountPositive() {
        if (amount.signum() <= 0) {
            throw ValidationException(
                errorCode = ErrorCode.INVALID_FIELD.code,
                message = "Deposit amount '$amount' must be positive",
            )
        }
    }

    private fun WithdrawRequest.validateAmountPositive() {
        if (amount.signum() <= 0) {
            throw ValidationException(
                errorCode = ErrorCode.INVALID_FIELD.code,
                message = "Withdraw amount '$amount' must be positive",
            )
        }
    }

    private fun TransferRequest.validateAmountPositive() {
        if (amount.signum() <= 0) {
            throw ValidationException(
                errorCode = ErrorCode.INVALID_FIELD.code,
                message = "Transfer amount '$amount' must be positive",
            )
        }
    }

    private fun TransferRequest.validateSourceAndDestinationAreDifferent() {
        if (sourceAccountId == destinationAccountId) {
            throw ValidationException(
                errorCode = ErrorCode.INVALID_FIELD.code,
                message = "Source and destination accounts must be different accounts, but both are '$sourceAccountId'",
            )
        }
    }

    private fun resolveTransferAccount(
        accountId: UUID,
        customerId: String,
    ): ResolvedAccount =
        when (val resolvedAccount = accountResolver.resolve(accountId)) {
            is ResolvedAccount.Main -> {
                validateMainAccountOwnership(resolvedAccount.account, customerId)
                resolvedAccount
            }

            is ResolvedAccount.Goal -> {
                validateGoalAccountOwnership(resolvedAccount.account, customerId)
                validateGoalAccountActive(resolvedAccount.account)
                resolvedAccount
            }

            null -> {
                throw RecordDoesNotExistException(
                    errorCode = ErrorCode.ACCOUNT_NOT_FOUND.code,
                    message = "Account '$accountId' does not exist",
                )
            }
        }

    private fun validateSufficientFundsForSource(
        sourceAccount: ResolvedAccount,
        amount: BigDecimal,
    ) {
        when (sourceAccount) {
            is ResolvedAccount.Main -> validateMainAccountHasSufficientFunds(sourceAccount.id, amount)
            is ResolvedAccount.Goal -> validateGoalAccountHasSufficientFunds(sourceAccount.id, amount)
        }
    }

    private fun validateGoalAccountHasSufficientFunds(
        accountId: UUID,
        amount: BigDecimal,
    ) {
        val balance = balanceService.getGoalAccountBalance(accountId)
        if (balance.compareTo(amount) < 0) {
            throw ValidationException(
                errorCode = ErrorCode.INSUFFICIENT_FUNDS.code,
                message = "Goal account '$accountId' balance $balance is insufficient for $amount",
            )
        }
    }

    private fun validateMainAccountHasSufficientFunds(
        accountId: UUID,
        amount: BigDecimal,
    ) {
        val balance = balanceService.getMainAccountBalance(accountId)
        if (balance.compareTo(amount) < 0) {
            throw ValidationException(
                errorCode = ErrorCode.INSUFFICIENT_FUNDS.code,
                message = "Main account '$accountId' balance $balance is insufficient for $amount",
            )
        }
    }

    private fun GoalAccountCreationRequest.validateAccountNameLength() {
        if ((name?.length ?: 0) > MAX_ACCOUNT_NAME_LENGTH) {
            throw ValidationException(
                errorCode = ErrorCode.INVALID_FIELD.code,
                message = "Account name must not exceed $MAX_ACCOUNT_NAME_LENGTH characters",
            )
        }
    }

    private fun AccountCreationRequest.validateDenominationSupported(supported: List<String>) {
        if (denomination !in supported) {
            throw ValidationException(
                errorCode = ErrorCode.UNSUPPORTED_CURRENCY.code,
                message = "Denomination '$denomination' is not supported; supported denominations: $supported",
            )
        }
    }

    private fun MainAccountCreationRequest.validateInitialAmountNotNegative() {
        val initial = amount ?: return
        if (initial.signum() < 0) {
            throw ValidationException(
                errorCode = ErrorCode.INVALID_INITIAL_BALANCE.code,
                message = "Initial amount '$initial' must not be negative",
            )
        }
    }

    private fun MainAccountCreationRequest.validateCustomerHasNoMainAccount() {
        if (mainAccountRepository.existsByCustomerId(customerId)) {
            throw ValidationException(
                errorCode = ErrorCode.CUSTOMER_ALREADY_HAS_MAIN_ACCOUNT.code,
                message = "Customer '${customerId.maskCustomerId()}' already has a main account",
            )
        }
    }

    private fun GoalAccountCreationRequest.validateMainAccountOwnershipForGoalAccount() {
        validateMainAccountOwnership(mainAccountId, customerId)
    }

    fun validateMainAccountOwnership(
        mainAccountId: UUID,
        customerId: String,
    ) {
        validateMainAccountOwnership(findMainAccount(mainAccountId), customerId)
    }

    fun validateMainAccountOwnership(
        mainAccount: MainAccountEntity,
        customerId: String,
    ) {
        if (mainAccount.status != AccountStatus.ACTIVE) {
            throw ValidationException(
                errorCode = ErrorCode.MAIN_ACCOUNT_NOT_ACTIVE.code,
                message = "Main account '${mainAccount.id}' is not active (status: ${mainAccount.status})",
            )
        }
        if (mainAccount.customerId != customerId) {
            val maskedCustomerId = customerId.maskCustomerId()
            throw ValidationException(
                errorCode = ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code,
                message = "Main account '${mainAccount.id}' does not belong to customer '$maskedCustomerId'",
            )
        }
    }

    private fun GoalAccountCreationRequest.validateGoalAccountLimitNotReached() {
        val currentCount = goalAccountRepository.countByMainAccountIdAndStatus(mainAccountId, AccountStatus.ACTIVE)
        if (currentCount >= goalAccountProperties.limitPerMainAccount) {
            throw ValidationException(
                errorCode = ErrorCode.GOAL_ACCOUNT_LIMIT_REACHED.code,
                message =
                    "Main account '$mainAccountId' has reached its goal account limit of ${goalAccountProperties.limitPerMainAccount}",
            )
        }
    }

    private fun GoalAccountCreationRequest.validateSufficientFunds() {
        val initial = initialBalance ?: return
        if (initial.signum() < 0) {
            throw ValidationException(
                errorCode = ErrorCode.INVALID_INITIAL_BALANCE.code,
                message = "Initial balance '$initial' must not be negative",
            )
        }
        validateMainAccountHasSufficientFunds(mainAccountId, initial)
    }

    private fun findMainAccount(mainAccountId: UUID): MainAccountEntity =
        mainAccountRepository.findById(mainAccountId).orElse(null)
            ?: throw RecordDoesNotExistException(
                errorCode = ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code,
                message = "Main account '$mainAccountId' does not exist",
            )

    private fun findGoalAccount(goalAccountId: UUID): GoalAccountEntity =
        goalAccountRepository.findById(goalAccountId).orElse(null)
            ?: throw RecordDoesNotExistException(
                errorCode = ErrorCode.GOAL_ACCOUNT_NOT_FOUND.code,
                message = "Goal account '$goalAccountId' does not exist",
            )

    fun validateGoalAccountOwnership(
        goalAccount: GoalAccountEntity,
        customerId: String,
    ) {
        val maskedCustomerId = customerId.maskCustomerId()
        if (goalAccount.customerId != customerId) {
            throw ValidationException(
                errorCode = ErrorCode.GOAL_ACCOUNT_INVALID_OWNERSHIP.code,
                message = "Goal account '${goalAccount.id}' does not belong to customer '$maskedCustomerId'",
            )
        }
    }

    private fun validateGoalAccountActive(goalAccount: GoalAccountEntity) {
        if (goalAccount.status != AccountStatus.ACTIVE) {
            throw ValidationException(
                errorCode = ErrorCode.GOAL_ACCOUNT_NOT_ACTIVE.code,
                message = "Goal account '${goalAccount.id}' is not active (status: ${goalAccount.status})",
            )
        }
    }

    private fun validateMainAccountActive(mainAccountId: UUID) {
        val mainAccount = findMainAccount(mainAccountId)
        if (mainAccount.status != AccountStatus.ACTIVE) {
            throw ValidationException(
                errorCode = ErrorCode.MAIN_ACCOUNT_NOT_ACTIVE.code,
                message = "Main account '${mainAccount.id}' is not active (status: ${mainAccount.status})",
            )
        }
    }

    fun validateCustomerExists(customerId: String) {
        if (!customerRepository.existsById(customerId)) {
            throw RecordDoesNotExistException(
                errorCode = ErrorCode.CUSTOMER_NOT_FOUND.code,
                message = "Customer '${customerId.maskCustomerId()}' does not exist",
            )
        }
    }

    // TODO make account length configirable at application level. At DB level it should be larger than the config
    companion object {
        private const val MAX_ACCOUNT_NAME_LENGTH = 25
    }
}
