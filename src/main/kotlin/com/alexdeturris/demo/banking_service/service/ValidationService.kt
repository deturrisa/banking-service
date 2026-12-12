package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.CustomerRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class ValidationService(
    private val customerRepository: CustomerRepository,
    private val mainAccountRepository: MainAccountRepository,
) {
    fun validate(request: MainAccountCreationRequest): Unit =
        with(request) {
            validateCustomerExists(customerId)
            validateCustomerHasNoMainAccount()
        }

    fun validate(request: GoalAccountCreationRequest): Unit =
        with(request) {
            validateCustomerExists(customerId)
            validateMainAccountExists(mainAccountId)
            validateMainAccountOwnership(mainAccountId, customerId)
        }

    private fun validateMainAccountExists(mainAccountId: UUID) {
        if (!mainAccountRepository.existsById(mainAccountId)) {
            throw RecordDoesNotExistException(
                errorCode = ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code,
                message = "Parent main account '$mainAccountId' does not exist",
            )
        }
    }

    private fun validateMainAccountOwnership(
        mainAccountId: UUID,
        customerId: String,
    ) {
        if (!mainAccountRepository.existsByIdAndCustomerId(mainAccountId, customerId)) {
            throw ValidationException(
                errorCode = ErrorCode.MAIN_ACCOUNT_INVALID_OWNERSHIP.code,
                message = "Parent main account '$mainAccountId' does not belong to customer '$customerId'",
            )
        }
    }

    private fun validateCustomerExists(customerId: String) {
        if (!customerRepository.existsById(customerId)) {
            throw RecordDoesNotExistException(
                errorCode = ErrorCode.CUSTOMER_NOT_FOUND.code,
                message = "Customer '$customerId' does not exist",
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
}
