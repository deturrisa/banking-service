package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.model.CustomerAccounts
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.GoalAccountResponse
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.model.MainAccountResponse
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.util.toScale2
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.util.UUID

@Service
class AccountQueryService(
    private val validationService: ValidationService,
    private val balanceService: BalanceService,
    private val mainAccountRepository: MainAccountRepository,
    private val goalAccountRepository: GoalAccountRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @Transactional(readOnly = true)
    fun getTotalBalance(customerId: String): BigDecimal {
        validationService.validateCustomerExists(customerId)
        val mainBalance =
            mainAccountRepository
                .findByCustomerId(customerId)
                ?.let { balanceService.getMainAccountBalance(it.id) }
                ?: BigDecimal.ZERO
        val goalBalance =
            goalAccountRepository
                .findAllByCustomerId(customerId)
                .let { goalAccounts -> balanceService.getGoalAccountBalances(goalAccounts.map { it.id }) }
                .values
                .fold(BigDecimal.ZERO) { sum, balance -> sum.add(balance) }
        val total = mainBalance.add(goalBalance).toScale2()
        logger.info("Total balance computed for customer accounts")
        return total
    }

    @Transactional(readOnly = true)
    fun getAccounts(customerId: String): CustomerAccounts {
        logger.debug("Assembling customer accounts")
        val mainAccount = getMainAccount(customerId)
        val goalAccounts = getGoalAccounts(customerId)
        val totalBalance =
            goalAccounts.fold(mainAccount.balance) { sum, goalAccount ->
                sum.add(goalAccount.balance)
            }
        return CustomerAccounts(
            mainAccount = mainAccount,
            goalAccounts = goalAccounts,
            totalBalance = totalBalance,
        ).also { logger.info("Customer accounts assembled") }
    }

    @Transactional(readOnly = true)
    fun getMainAccount(customerId: String): MainAccountResponse {
        logger.debug("Fetching main account")
        val mainAccount = findMainAccount(customerId)
        return MainAccountResponse(
            mainAccount = MainAccount.from(mainAccount),
            balance = balanceService.getMainAccountBalance(mainAccount.id),
        )
    }

    @Transactional(readOnly = true)
    fun getGoalAccounts(customerId: String): List<GoalAccountResponse> {
        logger.debug("Fetching goal accounts")
        val goalAccounts = goalAccountRepository.findAllByCustomerId(customerId)
        val balances = balanceService.getGoalAccountBalances(goalAccounts.map { it.id })
        return goalAccounts.map { goalAccount ->
            GoalAccountResponse(
                goalAccount = GoalAccount.from(goalAccount),
                balance = balances.getValue(goalAccount.id),
            )
        }
    }

    @Transactional(readOnly = true)
    fun getGoalAccount(
        customerId: String,
        goalAccountId: UUID,
    ): GoalAccountResponse {
        logger.debug("Fetching goal account: {}", goalAccountId)
        val goalAccount = findGoalAccount(goalAccountId)
        validationService.validateGoalAccountOwnership(goalAccount, customerId)
        return GoalAccountResponse(
            goalAccount = GoalAccount.from(goalAccount),
            balance = balanceService.getGoalAccountBalance(goalAccount.id),
        )
    }

    private fun findMainAccount(customerId: String) =
        mainAccountRepository.findByCustomerId(customerId)
            ?: throw RecordDoesNotExistException(
                errorCode = ErrorCode.MAIN_ACCOUNT_NOT_FOUND.code,
                message = "Main account for customer '$customerId' does not exist",
            )

    private fun findGoalAccount(goalAccountId: UUID) =
        goalAccountRepository.findById(goalAccountId).orElseThrow {
            RecordDoesNotExistException(
                errorCode = ErrorCode.GOAL_ACCOUNT_NOT_FOUND.code,
                message = "Goal account '$goalAccountId' does not exist",
            )
        }
}
