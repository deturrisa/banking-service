# Background

This banking-service is a Spring Boot / Kotlin project that serves as a POC for simple banking operations.

The bank supports two types of accounts:

1. **Main Account** - The single main account created for a customer after they have successfully onboarded.
2. **Goal Account** - A savings account which customers can name according to their savings target and cannot exist without a main account. Customers can have up to 3 (limit configurable) goal accounts.

## Operations

The below matrix details the operations each account supports

|  | **Main Account** | **Goal Account** |
| --- | --- | --- |
| **Account Creation** | From existing customer ✅ | From existing main account ✅ |
| **Deposit** | Deposit directly ✅ | Deposit directly ❌ |
| **Withdraw** | Withdraw directly ✅ | Withdraw directly ❌ |
| **Transfer** | Transfer to goal account ✅ | Transfer to main account ✅<br>Transfer to goal account ✅ |
| **Closure** | Closure supported ❌ | Closure supported ✅ |
| **Balance** | Includes get balance across all accounts ✅ | Includes get balance across all accounts ✅ |
| **Overdraft** | Not supported ❌ | Not supported ❌ |

## Transactions

- Balances are not stored at account level but are derived from transaction snapshots per account id from a separate table
- Account Transfers and goal account closure transactions are atomic, either both transaction snapshots are committed or none at all
- The Unique constraint: `(request_id, type)` allows multiple transactions whilst detecting reuse of the same key for a different operation.
- If an operation fails the whole database transaction rolls back so no partial snapshots remain, account locks are released and the client can retry with a new request id or the same request id (incase first response was lost)
- Every money movement generates one or more immutable transaction snapshots, the following matrix demonstrates transaction postings for a positive amount

| Operation | Transaction(s) |
| --- | --- |
| Create main account | CREDIT / Main Account |
| Create goal account | CREDIT / Goal Account<br><br>DEBIT / Main Account |
| Close goal account | CREDIT / Main Account<br><br>DEBIT / Goal Account |
| Transfer | CREDIT / Target Account<br><br>DEBIT / Source Account |
| Deposit | CREDIT / Main Account |
| Withdraw | DEBIT / Main Account |

*Note: For account creations with no initial amount a single CREDIT transaction is posted with `amount = 0`*

# Idempotent behaviour

- Every write operation accepts a client supplied `requestId` and an `OperationType` which is derived from the service depending on the operation
- If the same requestId with the same operation is called a second time then the original result is returned allowing safe retry
- If the same requestId with a different operation is called then an idempotency conflict is thrown

# Concurrency

Withdraws and transfer operations take a pessimistic write lock on the source account row before reading the balance and writing transaction snapshots.

- Balance is always recalculated during lock where concurrent attempts to spend the same funds cannot both succeed.
- Transfer only locks the source account so no two operations can hold locks in opposite order and a deadlock cannot form.
- Balance cannot go into overdraft, if one transaction makes the balance negative an exception is thrown

# Validation

- Account ownership
- Account status must be active for operations
- Positive amounts
- Main Account supports PHP (configurable)
- Goal Accounts support PHP, HKD, USD (configurable)
- Goal-account limit per main account
- Sufficient funds (where required)
- Cannot transfer to same account

## UML

![UML class diagram](docs/images/uml.jpeg)

## Sequence Diagram

![Sequence diagram](docs/images/sequence-diagram.jpeg)

# Development Lifecycle

- A ‘meeting’ held with Grok A.I to spike the project and draft tickets via a MCP connector in Linear (see TICKETS.md)
- A local instance of Qwen 4 was used for implementation at a cost of $0 token usage and its behaviour set as a pair programmer (see AGENTS.md)
- Qwen followed a TDD approach, wrote the tests first and minimal service scaffolding
- I implemented the logic, prefixing each commit with the respective ticket name
- Tests pass, commits are pushed with guardrails in GitHub actions highlighting any failures in tests or ktlint
- Qwen4 called again for a final code review highlighting any gaps, optimisation or refactoring
- For a more detailed insight
- This Readme is human authored

# Design decisions

- Balances are computed and never mutated in place which allows an audit trail of transactions
- Re use transaction snapshots for idempotency handling; a real production system would expect an external store for idempotency keys with TTL
- Explicit locking chosen over optimistic versioning so the concurrent transfer test is deterministic no overdraft can be reproduced
- Two transactions share the same uniqueness, so they can coexist

## Assumptions

- No REST layer, entry points are within the service directly.
- Assume customer has onboarded successfully via a service that is out of scope.
- It was overlooked that customer *should* provide an initial amount so in the scope of this project a customer can open an account with zero or more amount

# Running

```bash
# default run of the happy paths
./gradlew bootRun
#or
./gradlew bootRun --args='--case=happy'
#unhappy paths
./gradlew bootRun --args='--case=unhappy'
#add a delay between cases
./gradlew bootRun --args='--case=happy   --case-delay=5'
#test
./gradlew test
```