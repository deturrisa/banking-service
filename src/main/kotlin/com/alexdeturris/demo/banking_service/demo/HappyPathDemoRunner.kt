package com.alexdeturris.demo.banking_service.demo

import com.alexdeturris.demo.banking_service.model.DepositRequest
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.model.GoalAccountCloseRequest
import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.model.TransferRequest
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
class HappyPathDemoRunner(
    private val console: DemoConsole,
    private val mainAccountService: MainAccountService,
    private val goalAccountService: GoalAccountService,
    private val transferService: TransferService,
    private val accountQueryService: AccountQueryService,
    private val applicationArguments: ApplicationArguments,
) : CommandLineRunner {
    override fun run(vararg args: String) {
        if (!DemoArguments.runsHappy(applicationArguments)) return

        console.banner(
            "Happy path demo",
            "every step runs against the seeded demo customers",
        )

        val customer = DemoCustomers.ariaWhitfield
        val mainAccount = openMainAccount(customer)
        depositAdditionalFunds(customer, mainAccount)
        val holidayFund = openHolidayFund(customer, mainAccount)
        transferFromMainAccountToGoalAccount(customer, mainAccount, holidayFund)
        transferFromGoalAccountToMainAccount(customer, mainAccount, holidayFund)
        transferBetweenGoalAccounts(customer, mainAccount, holidayFund)
        reportPerAccountBalances(customer)
        reportTotalBalance(customer)
        closeGoalAccountAndSweepBalance(customer, holidayFund)
        reportFinalState(customer)
    }

    private fun openMainAccount(customer: DemoCustomer): MainAccount {
        val initialDeposit = BigDecimal("1000.00")
        console.case(1, "Customer creates a MainAccount with an initial deposit")
        val request =
            MainAccountCreationRequest(
                requestId = newRequestId(),
                customerId = customer.id,
                denomination = DENOMINATION,
                clientTimestamp = Instant.now(),
                amount = initialDeposit,
            )

        val account = mainAccountService.create(request)
        console.detail("Action", "${customer.name} opens a main account funded with $initialDeposit $DENOMINATION")
        console.detail("Result", "main account opened with status ${account.status}")
        reportAccountState(customer)
        return account
    }

    private fun depositAdditionalFunds(
        customer: DemoCustomer,
        mainAccount: MainAccount,
    ) {
        val deposit = BigDecimal("500.00")
        console.case(2, "Customer deposits additional funds into the MainAccount")
        val request =
            DepositRequest(
                requestId = newRequestId(),
                customerId = customer.id,
                accountId = mainAccount.id,
                amount = deposit,
                clientTimestamp = Instant.now(),
            )

        mainAccountService.deposit(request)
        console.detail("Action", "${customer.name} deposits a further $deposit $DENOMINATION")
        reportAccountState(customer)
    }

    private fun openHolidayFund(
        customer: DemoCustomer,
        mainAccount: MainAccount,
    ): GoalAccount {
        console.case(3, "Customer creates a GoalAccount under the MainAccount")
        val goalAccount =
            createGoalAccount(customer, mainAccount, name = "Holiday Fund", initialBalance = BigDecimal("250.00"))
        console.detail("Action", "${customer.name} opens the goal account 'Holiday Fund' funded with 250.00")
        console.detail("Result", "goal account 'Holiday Fund' opened with status ${goalAccount.status}")
        reportAccountState(customer)
        return goalAccount
    }

    private fun transferFromMainAccountToGoalAccount(
        customer: DemoCustomer,
        mainAccount: MainAccount,
        holidayFund: GoalAccount,
    ) {
        val amount = BigDecimal("200.00")
        console.case(4, "Transfer from MainAccount to GoalAccount")
        val request = transferRequest(customer, mainAccount.id, holidayFund.id, amount)

        transferService.transfer(request)
        console.detail("Action", "transfer of $amount $DENOMINATION from the main account to 'Holiday Fund'")
        reportAccountState(customer)
    }

    private fun transferFromGoalAccountToMainAccount(
        customer: DemoCustomer,
        mainAccount: MainAccount,
        holidayFund: GoalAccount,
    ) {
        val amount = BigDecimal("100.00")
        console.case(5, "Transfer from GoalAccount back to MainAccount")
        val request = transferRequest(customer, holidayFund.id, mainAccount.id, amount)

        transferService.transfer(request)
        console.detail("Action", "transfer of $amount $DENOMINATION from 'Holiday Fund' back to the main account")
        reportAccountState(customer)
    }

    private fun transferBetweenGoalAccounts(
        customer: DemoCustomer,
        mainAccount: MainAccount,
        holidayFund: GoalAccount,
    ) {
        console.case(6, "Transfer between two GoalAccounts")
        val emergencyFund =
            createGoalAccount(customer, mainAccount, name = "Emergency Fund", initialBalance = BigDecimal("150.00"))
        val amount = BigDecimal("50.00")
        val request = transferRequest(customer, holidayFund.id, emergencyFund.id, amount)

        transferService.transfer(request)
        console.detail(
            "Setup",
            "a second goal account 'Emergency Fund' is opened and funded with 150.00 before the transfer",
        )
        console.detail("Action", "transfer of $amount $DENOMINATION from 'Holiday Fund' to 'Emergency Fund'")
        reportAccountState(customer)
    }

    private fun reportPerAccountBalances(customer: DemoCustomer) {
        console.case(7, "Check per account balances")
        console.detail("Action", "read the balance of every account held by ${customer.name}")
        reportAccountState(customer)
    }

    private fun reportTotalBalance(customer: DemoCustomer) {
        console.case(8, "Check total balance across MainAccount and all GoalAccounts")
        console.detail("Action", "read the combined balance across every account held by ${customer.name}")
        console.detail("Total", "total balance is ${accountQueryService.getTotalBalance(customer.id)}")
    }

    private fun closeGoalAccountAndSweepBalance(
        customer: DemoCustomer,
        holidayFund: GoalAccount,
    ) {
        console.case(9, "Close a GoalAccount and sweep remaining balance to the MainAccount")
        val request =
            GoalAccountCloseRequest(
                requestId = newRequestId(),
                goalAccountId = holidayFund.id,
                customerId = customer.id,
                clientTimestamp = Instant.now(),
            )

        goalAccountService.close(request)
        console.detail("Action", "${customer.name} closes 'Holiday Fund' and sweeps its balance to the main account")
        reportAccountState(customer)
    }

    private fun reportFinalState(customer: DemoCustomer) {
        console.case(10, "Verify final balances and the closed GoalAccount status")
        console.detail("Action", "read every account again to confirm the sweep landed and 'Holiday Fund' is closed")
        reportAccountState(customer)
        console.detail("Total", "total balance is ${accountQueryService.getTotalBalance(customer.id)}")
    }

    private fun createGoalAccount(
        customer: DemoCustomer,
        mainAccount: MainAccount,
        name: String,
        initialBalance: BigDecimal,
    ): GoalAccount {
        val request =
            GoalAccountCreationRequest(
                requestId = newRequestId(),
                customerId = customer.id,
                mainAccountId = mainAccount.id,
                name = name,
                denomination = DENOMINATION,
                initialBalance = initialBalance,
                clientTimestamp = Instant.now(),
            )

        return goalAccountService.create(request)
    }

    private fun reportAccountState(customer: DemoCustomer) {
        val mainAccountResponse = accountQueryService.getMainAccount(customer.id)
        console.detail("Main", "main account balance is ${mainAccountResponse.balance}")
        accountQueryService.getGoalAccounts(customer.id).forEach { goalAccount ->
            console.detail(
                "Goal",
                "'${goalAccount.goalAccount.name}' balance is ${goalAccount.balance} with status " +
                    "${goalAccount.goalAccount.status}",
            )
        }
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

    private fun newRequestId(): String = UUID.randomUUID().toString()

    companion object {
        private const val DENOMINATION = "PHP"
    }
}
