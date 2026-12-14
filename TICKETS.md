# Tickets

| Ticket  | Title                                                          | Description                                                                                     |
| ------- | -------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| BIG-163 | Define data models for banking service                          | Define core entities (Customer, MainAccount, GoalAccount, TransactionSnapshot) before implementation. |
| BIG-164 | Initialize Spring Boot project                                  | Scaffold Spring Boot (Kotlin, JPA, H2, validation) via Initializr and baseline project structure.   |
| BIG-165 | Seed customer data for demo                                     | Seed pre onboarded customers so account flows can run against existing customers.               |
| BIG-166 | Create MainAccount and implement idempotency for POST requests  | Create MainAccount for a seeded customer; introduce requestId based idempotency for POST operations. |
| BIG-167 | Create GoalAccount                                              | Create GoalAccount under an existing MainAccount, with optional initial funding from main.      |
| BIG-168 | Deposit into MainAccount                                        | Deposit funds into MainAccount only; write a CREDIT TransactionSnapshot.                        |
| BIG-169 | Withdraw from MainAccount                                       | Withdraw from MainAccount; write a DEBIT snapshot with no-overdraft enforcement.                |
| BIG-170 | Transfer between any two accounts                               | Bi directional transfer with dual transaction snapshots, locking, and concurrency safety.       |
| BIG-171 | Close GoalAccount and sweep balance to MainAccount              | Close a goal account and sweep any remaining balance back to the parent main account.           |
| BIG-172 | Write README                                                    | -                                                                                               |
| BIG-173 | Get MainAccount balance                                         | Balance lookup for a MainAccount derived from the transaction .                                 |
| BIG-175 | Get total balance across MainAccount and all GoalAccounts       | Query  for main, goal, and aggregated balances across a customer's accounts.                    |
| BIG-176 | Demo runner happy path scenarios                                | Startup demo runner that narrates labeled happy path scenarios through the Spring context.      |
| BIG-177 | Demo runner  unhappy path scenarios (optional)                  | Optional companion runner covering failure/rejection scenarios.                                 |
| BIG-178 | Add supported currencies to application.yml                     | Configure main (PHP only) and goal (PHP, HKD, USD) supported currencies.                        |
| BIG-179 | Add unit tests and ktlint to pipeline on push                   | CI: run unit tests and ktlint on push.                                                          |
| BIG-180 | Create AccountNumberGenerator                                   | Component to generate unique account numbers for new accounts.                                  |
| BIG-181 | Create Repository Tests                                         | tests for repositories.                                                                         |
| BIG-182 | Add Entity Listener for Account History                         | JPA entity listener to support mock account history tracking.                                   |
| BIG-183 | Refactor Idempotency Consistency                                | Removed redundant pattern                                                                       |
| BIG-186 | Confirm two snapshots are published for each transaction everywhere | Ensure dual-leg operations always publish both DEBIT and CREDIT snapshots.                   |
| BIG-187 | Check for optimization                                          | Review and apply performance/structure optimizations.                                           |
| BIG-188 | Cover transaction status: failed or refunded operations         | Model/demo failed or refunded transaction states in the current design.                         |
| BIG-189 | Improve logging                                                 | Structured info logging at service entry points and key steps.                                  |
| BIG-190 | Demo runners — happy and unhappy path scenarios                 | Consolidated ticket for happy- and unhappy-path demo runners (supersedes split tickets).        |