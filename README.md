## Contents

- [Background](#background)
  - [Operations](#operations)
  - [Transactions](#transactions)
- [Idempotent behaviour](#idempotent-behaviour)
- [Concurrency](#concurrency)
- [Validation](#validation)
- [Diagrams](#diagrams)
  - [UML](#uml)
  - [Sequence Diagram](#sequence-diagram)
- [Development Lifecycle](#development-lifecycle)
- [Design decisions](#design-decisions)
  - [Assumptions](#assumptions)

# Background

This banking-service is a Spring Boot / Kotlin project that serves as a POC for simple banking operations. You can run the service as follows:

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

# Diagrams

## UML

```mermaid
classDiagram
    class Customer {
        +String id
        +String name
        +Instant createdAt
        +Instant updatedAt
    }

    class MainAccount {
        +UUID id
        +String customerId
        +String accountNumber
        +AccountStatus status
        +String denomination
        +String requestId
        +Instant createdAt
        +Instant updatedAt
    }

    class GoalAccount {
        +UUID id
        +String customerId
        +UUID mainAccountId
        +String accountName
        +AccountStatus status
        +String denomination
        +String requestId
        +Instant createdAt
        +Instant updatedAt
    }

    class TransactionSnapshot {
        +UUID id
        +TransactionType type
        +UUID accountId
        +BigDecimal amount
        +OperationType operationType
        +String requestId
        +Instant timestamp
    }

    class AccountStatus {
        <<enumeration>>
        ACTIVE
        CLOSED
    }

    class TransactionType {
        <<enumeration>>
        CREDIT
        DEBIT
    }

    class OperationType {
        <<enumeration>>
        CREATE_MAIN_ACCOUNT
        CREATE_GOAL_ACCOUNT
        DEPOSIT
        WITHDRAW
        TRANSFER
        CLOSE_GOAL_ACCOUNT
    }

    Customer "1" --> "1" MainAccount
    Customer "1" --> "*" GoalAccount
    MainAccount "1" --> "*" GoalAccount
    TransactionSnapshot ..> MainAccount : accountId
    TransactionSnapshot ..> GoalAccount : accountId
    MainAccount --> AccountStatus
    GoalAccount --> AccountStatus
    TransactionSnapshot --> TransactionType
    TransactionSnapshot --> OperationType

    note for Customer "PK on id"
    note for MainAccount "PK on id<br/>UK on customerId, accountNumber and requestId"
    note for GoalAccount "PK on id<br/>FK on customerId and mainAccountId<br/>UK on requestId"
    note for TransactionSnapshot "PK on id<br/>UK on (requestId, type)"
```

## Sequence Diagram

```mermaid
sequenceDiagram
    actor Client
    participant MainAccountService
    participant GoalAccountService
    participant TransferService
    participant TransactionService
    participant BalanceService

    Note over Client,BalanceService: Create Main Account
    Client->>MainAccountService: create(request)
    MainAccountService->>TransactionService: post CREDIT snapshot (optional initial amount)
    MainAccountService-->>Client: MainAccount

    Note over Client,BalanceService: Deposit
    Client->>MainAccountService: deposit(request)
    MainAccountService->>TransactionService: post CREDIT snapshot
    MainAccountService-->>Client: TransactionSnapshot

    Note over Client,BalanceService: Withdraw
    Client->>MainAccountService: withdraw(request)
    MainAccountService->>TransactionService: post DEBIT snapshot
    MainAccountService-->>Client: TransactionSnapshot

    Note over Client,BalanceService: Create Goal Account
    Client->>GoalAccountService: create(request)
    GoalAccountService->>TransactionService: post CREDIT snapshot on goal
    opt funded from main
        GoalAccountService->>TransactionService: post DEBIT snapshot on main
    end
    GoalAccountService-->>Client: GoalAccount

    Note over Client,BalanceService: Transfer
    Client->>TransferService: transfer(request)
    TransferService->>TransactionService: post DEBIT snapshot on source
    TransferService->>TransactionService: post CREDIT snapshot on destination
    TransferService-->>Client: result

    Note over Client,BalanceService: Close Goal Account
    Client->>GoalAccountService: close(request)
    GoalAccountService->>BalanceService: get remaining balance
    opt remaining is greater than zero
        GoalAccountService->>TransactionService: post DEBIT snapshot on goal
        GoalAccountService->>TransactionService: post CREDIT snapshot on main
    end
    GoalAccountService-->>Client: closed GoalAccount
```

# Development Lifecycle

- A ‘meeting’ held with Grok A.I to spike the project and draft tickets via a MCP connector in Linear (see TICKETS.md)
- A local instance of Qwen 4 was used for implementation at a cost of $0 token usage and its behaviour set as a pair programmer (see AGENTS.md)
- Qwen followed a TDD approach, wrote the tests first and minimal service scaffolding
- I implemented the logic, prefixing each commit with the respective ticket name
- Tests pass, commits are pushed with guardrails in GitHub actions highlighting any failures in tests or ktlint
- Qwen4 called again for a final code review highlighting any gaps, optimisation or refactoring
- For a more detailed insight refer to AGENTS.md
- The mermaid diagrams were generated by Qwen4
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
