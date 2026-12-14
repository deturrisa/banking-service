package com.alexdeturris.demo.banking_service.demo

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.exception.ValidationException
import com.alexdeturris.demo.banking_service.model.DepositRequest
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.GoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.TransferRequest
import com.alexdeturris.demo.banking_service.model.WithdrawRequest
import com.alexdeturris.demo.banking_service.service.AccountQueryService
import com.alexdeturris.demo.banking_service.service.GoalAccountService
import com.alexdeturris.demo.banking_service.service.MainAccountService
import com.alexdeturris.demo.banking_service.service.TransferService
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.CommandLineRunner
import org.springframework.stereotype.Component
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Component
class UnhappyPathDemoRunner(
    private val console: DemoConsole,
    private val mainAccountService: MainAccountService,
    private val goalAccountService: GoalAccountService,
    private val transferService: TransferService,
    private val accountQueryService: AccountQueryService,
    private val applicationArguments: ApplicationArguments,
) : CommandLineRunner {
    override fun run(vararg args: String) {
        if (!DemoArguments.runsUnhappy(applicationArguments)) return

        console.banner(
            "Starting unhappy path demo",
            "every case is rejected by the domain, later cases reuse the accounts the earlier cases opened",
        )

        val nadiaCreationRequestId = overdraftWithdrawalIsRejected()
        goalAccountOverdraftTransferIsRejected()
        goalAccountLimitIsEnforced()
        duplicateRequestIdReturnsTheOriginalResult()
        crossOperationRequestIdCollisionIsRejected(nadiaCreationRequestId)
        operationOnAClosedGoalAccountIsRejected()
        transferToANonExistentAccountIsRejected()
    }

    private fun overdraftWithdrawalIsRejected(): String {
        val customer = DemoCustomers.nadiaOkafor
        val openingDeposit = BigDecimal("100.00")
        val openingRequestId = newRequestId()
        val mainAccount =
            mainAccountService.create(
                MainAccountCreationRequest(
                    requestId = openingRequestId,
                    customerId = customer.id,
                    denomination = DENOMINATION,
                    clientTimestamp = Instant.now(),
                    amount = openingDeposit,
                ),
            )
        console.case(1, "Withdrawal that would overdraft a MainAccount")
        val request =
            WithdrawRequest(
                requestId = newRequestId(),
                customerId = customer.id,
                accountId = mainAccount.id,
                amount = BigDecimal("500.00"),
                clientTimestamp = Instant.now(),
            )

        reportRejection("withdraw 500.00 from a main account holding $openingDeposit") {
            mainAccountService.withdraw(request)
        }
        console.detail("Balance", "main account balance is unchanged at ${mainBalance(customer)}")
        return openingRequestId
    }

    private fun goalAccountOverdraftTransferIsRejected() {
        val customer = DemoCustomers.tomasHalvorsen
        val mainAccount = openMainAccount(customer, BigDecimal("1000.00"))
        val savings = createGoalAccount(customer, mainAccount, name = "Savings", initialBalance = BigDecimal("50.00"))
        console.case(2, "Transfer from a GoalAccount that would make it negative")
        val request = transferRequest(customer, savings.id, mainAccount.id, BigDecimal("200.00"))

        reportRejection("transfer 200.00 out of 'Savings' which only holds 50.00") {
            transferService.transfer(request)
        }
        console.detail("Balance", "'Savings' balance is unchanged at ${goalAccountBalance(customer, savings.id)}")
    }

    private fun goalAccountLimitIsEnforced() {
        val customer = DemoCustomers.priyaRaman
        val mainAccount = openMainAccount(customer, BigDecimal("1000.00"))
        createGoalAccount(customer, mainAccount, name = "Rent", initialBalance = null)
        createGoalAccount(customer, mainAccount, name = "Car", initialBalance = null)
        createGoalAccount(customer, mainAccount, name = "Travel", initialBalance = null)
        console.case(3, "Creating a fourth GoalAccount when the configurable limit is 3")
        val request =
            GoalAccountCreationRequest(
                requestId = newRequestId(),
                customerId = customer.id,
                mainAccountId = mainAccount.id,
                name = "Vacation",
                denomination = DENOMINATION,
                initialBalance = null,
                clientTimestamp = Instant.now(),
            )

        reportRejection("open a fourth goal account once three are already open") {
            goalAccountService.create(request)
        }
        console.detail("Result", "the main account still holds ${activeGoalAccountCount(customer)} goal accounts")
    }

    private fun duplicateRequestIdReturnsTheOriginalResult() {
        val customer = DemoCustomers.marcusChen
        console.case(4, "Duplicate requestId on account creation")
        val requestId = newRequestId()
        val request =
            MainAccountCreationRequest(
                requestId = requestId,
                customerId = customer.id,
                denomination = DENOMINATION,
                clientTimestamp = Instant.now(),
                amount = BigDecimal("750.00"),
            )

        val firstAttempt = mainAccountService.create(request)
        val secondAttempt = mainAccountService.create(request)
        console.detail("Action", "send the same creation request twice, reusing requestId $requestId")
        console.detail("Result", "the second call returned the original account, no second account was created")
        console.detail(
            "Check",
            "both calls resolved to the same account: ${firstAttempt.id == secondAttempt.id}",
        )
        console.detail("Balance", "main account balance is ${mainBalance(customer)}")
    }

    private fun crossOperationRequestIdCollisionIsRejected(reusedRequestId: String) {
        val customer = DemoCustomers.nadiaOkafor
        val mainAccount = accountQueryService.getMainAccount(customer.id).mainAccount
        console.case(5, "Cross operation requestId collision, a creation id reused for a deposit")
        val request =
            DepositRequest(
                requestId = reusedRequestId,
                customerId = customer.id,
                accountId = mainAccount.id,
                amount = BigDecimal("25.00"),
                clientTimestamp = Instant.now(),
            )

        reportRejection("deposit 25.00 reusing the requestId that opened the main account in case 1") {
            mainAccountService.deposit(request)
        }
    }

    private fun operationOnAClosedGoalAccountIsRejected() {
        val customer = DemoCustomers.tomasHalvorsen
        val mainAccount = accountQueryService.getMainAccount(customer.id).mainAccount
        val savings = accountQueryService.getGoalAccounts(customer.id).single { it.goalAccount.name == "Savings" }
        console.case(6, "Operation on a CLOSED account")
        closeGoalAccount(customer, savings.goalAccount.id)
        val request = transferRequest(customer, savings.goalAccount.id, mainAccount.id, BigDecimal("10.00"))

        reportRejection("transfer 10.00 out of 'Savings' after it has been closed") {
            transferService.transfer(request)
        }
    }

    private fun transferToANonExistentAccountIsRejected() {
        val customer = DemoCustomers.priyaRaman
        val mainAccount = accountQueryService.getMainAccount(customer.id).mainAccount
        console.case(7, "Transfer with a non existent account id")
        val request = transferRequest(customer, mainAccount.id, UUID.randomUUID(), BigDecimal("25.00"))

        reportRejection("transfer 25.00 to an account id that was never opened") {
            transferService.transfer(request)
        }
    }

    private fun reportRejection(
        attemptedAction: String,
        block: () -> Unit,
    ) {
        console.detail("Action", attemptedAction)
        try {
            block()
            console.detail("Outcome", "unexpectedly succeeded, the rejection never happened")
        } catch (exception: RuntimeException) {
            console.detail("Outcome", "rejected with ${errorCode(exception)} ${exceptionMessage(exception)}")
        }
    }

    private fun errorCode(exception: RuntimeException): String =
        when (exception) {
            is ValidationException -> exception.errorCode
            is RecordDoesNotExistException -> exception.errorCode
            is IdempotencyConflictException -> exception.errorCode
            else -> "UNKNOWN"
        }

    private fun exceptionMessage(exception: RuntimeException): String =
        when (exception) {
            is ValidationException,
            is RecordDoesNotExistException,
            is IdempotencyConflictException,
            -> exception.message ?: "the exception carried no message"

            else -> exception::class.java.simpleName
        }

    private fun openMainAccount(
        customer: DemoCustomer,
        amount: BigDecimal,
    ): MainAccount = mainAccountService.create(mainAccountCreationRequest(customer, amount))

    private fun mainAccountCreationRequest(
        customer: DemoCustomer,
        amount: BigDecimal,
    ) = MainAccountCreationRequest(
        requestId = newRequestId(),
        customerId = customer.id,
        denomination = DENOMINATION,
        clientTimestamp = Instant.now(),
        amount = amount,
    )

    private fun createGoalAccount(
        customer: DemoCustomer,
        mainAccount: MainAccount,
        name: String,
        initialBalance: BigDecimal?,
    ): GoalAccount = goalAccountService.create(goalAccountCreationRequest(customer, mainAccount, name, initialBalance))

    private fun goalAccountCreationRequest(
        customer: DemoCustomer,
        mainAccount: MainAccount,
        name: String,
        initialBalance: BigDecimal?,
    ) = GoalAccountCreationRequest(
        requestId = newRequestId(),
        customerId = customer.id,
        mainAccountId = mainAccount.id,
        name = name,
        denomination = DENOMINATION,
        initialBalance = initialBalance,
        clientTimestamp = Instant.now(),
    )

    private fun closeGoalAccount(
        customer: DemoCustomer,
        goalAccountId: UUID,
    ) {
        goalAccountService.close(
            GoalAccountCloseRequest(
                requestId = newRequestId(),
                goalAccountId = goalAccountId,
                customerId = customer.id,
                clientTimestamp = Instant.now(),
            ),
        )
    }

    private fun transferRequest(
        customer: DemoCustomer,
        sourceAccountId: UUID,
        destinationAccountId: UUID,
        amount: BigDecimal,
    ) = TransferRequest(
        requestId = newRequestId(),
        customerId = customer.id,
        denomination = DENOMINATION,
        sourceAccountId = sourceAccountId,
        destinationAccountId = destinationAccountId,
        amount = amount,
        clientTimestamp = Instant.now(),
    )

    private fun mainBalance(customer: DemoCustomer) = accountQueryService.getMainAccount(customer.id).balance

    private fun goalAccountBalance(
        customer: DemoCustomer,
        goalAccountId: UUID,
    ) = accountQueryService
        .getGoalAccounts(customer.id)
        .single { it.goalAccount.id == goalAccountId }
        .balance

    private fun activeGoalAccountCount(customer: DemoCustomer): Int =
        accountQueryService
            .getGoalAccounts(customer.id)
            .count { it.goalAccount.status == AccountStatus.ACTIVE }

    private fun newRequestId(): String = UUID.randomUUID().toString()

    companion object {
        private const val DENOMINATION = "PHP"
    }
}
