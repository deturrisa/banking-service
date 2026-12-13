package com.alexdeturris.demo.banking_service.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "transaction_snapshot")
class TransactionSnapshot(
    @Id
    val id: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16, updatable = false)
    val type: TransactionType,
    @Column(name = "account_id", nullable = false, updatable = false)
    val accountId: UUID,
    @Column(name = "amount", nullable = false, precision = 19, scale = 2, updatable = false)
    val amount: BigDecimal,
    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, length = 32, updatable = false)
    val operationType: OperationType,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    val status: TransactionStatus,
    @Column(name = "request_id", length = 64, updatable = false)
    val requestId: String,
    @Column(name = "timestamp", nullable = false, updatable = false)
    val timestamp: Instant,
)

enum class OperationType {
    CREATE_MAIN_ACCOUNT,
    CREATE_GOAL_ACCOUNT,
    DEPOSIT,
    WITHDRAW,
    TRANSFER,
    CLOSE_GOAL_ACCOUNT,
}

enum class TransactionStatus {
    COMPLETED,
    FAILED,
    REFUNDED,
}

enum class TransactionType {
    CREDIT,
    DEBIT,
}
