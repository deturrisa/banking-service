package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.config.CurrencyProperties
import com.alexdeturris.demo.banking_service.config.GoalAccountProperties
import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.AccountCreationRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class ValidationService(
    private val customerRepository: CustomerRepository,
    private val mainAccountRepository: MainAccountRepository,
    private val goalAccountRepository: GoalAccountRepository,
    private val goalAccountProperties: GoalAccountProperties,
    private val currencyProperties: CurrencyProperties,
    private val balanceService: BalanceService,
) {
    fun validate(request: MainAccountCreationRequest): Unit =
        with(request) {
            validateDenominationSupported(currencyProperties.mainAccountSupported)
            validateCustomerExists(customerId)
            validateCustomerHasNoMainAccount()
        }

    fun validate(request: GoalAccountCreationRequest): Unit =
        with(request) {
            validateAccountNameLength()
            validateDenominationSupported(currencyProperties.goalAccountSupported)
            validateCustomerExists(customerId)
            validateParentMainAccountOwnership()
            validateGoalAccountLimitNotReached()
            validateSufficientFunds()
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

    private fun MainAccountCreationRequest.validateCustomerHasNoMainAccount() {
        if (mainAccountRepository.existsByCustomerId(customerId)) {
            throw ValidationException(
                errorCode = ErrorCode.CUSTOMER_ALREADY_HAS_MAIN_ACCOUNT.code,
                message = "Customer '$customerId' already has a main account",
            )
        }
    }

    private fun GoalAccountCreationRequest.validateParentMainAccountOwnership() {
        validateMainAccountOwnership(mainAccountId, customerId)
    }

    fun validateMainAccountOwnership(
        mainAccountId: UUID,
        customerId: String,
    ) {
        val mainAccount = findMainAccount(mainAccountId)
        if (mainAccount.status != AccountStatus.ACTIVE) {
            throw ValidationException(
                errorCode = ErrorCode.MAIN_ACCOUNT_NOT_ACTIVE.code,
                message = "Main account '${mainAccount.id}' is not active (status: ${mainAccount.status})",
            )
        }
        if (mainAccount.customerId != customerId) {
            throw ValidationException(
                errorCode = ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code,
                message = "Parent main account '${mainAccount.id}' does not belong to customer '$customerId'",
            )
        }
    }

    private fun GoalAccountCreationRequest.validateGoalAccountLimitNotReached() {
        val currentCount = goalAccountRepository.countByMainAccountId(mainAccountId)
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
        val balance = balanceService.getMainAccountBalance(mainAccountId)
        if (balance.compareTo(initial) < 0) {
            throw ValidationException(
                errorCode = ErrorCode.INSUFFICIENT_FUNDS.code,
                message = "Main account '$mainAccountId' balance $balance is insufficient for initial balance $initial",
            )
        }
    }

    private fun findMainAccount(mainAccountId: UUID): MainAccountEntity =
        mainAccountRepository.findById(mainAccountId).orElse(null)
            ?: throw RecordDoesNotExistException(
                errorCode = ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code,
                message = "Parent main account '$mainAccountId' does not exist",
            )

    private fun validateCustomerExists(customerId: String) {
        if (!customerRepository.existsById(customerId)) {
            throw RecordDoesNotExistException(
                errorCode = ErrorCode.CUSTOMER_NOT_FOUND.code,
                message = "Customer '$customerId' does not exist",
            )
        }
    }

    companion object {
        private const val MAX_ACCOUNT_NAME_LENGTH = 25
    }
}
