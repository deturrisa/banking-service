package com.alexdeturris.demo.banking_service.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "account_history")
class AccountHistoryEntity(
    @Id
    val id: UUID,
    @Column(name = "account_id", nullable = false, updatable = false)
    val accountId: UUID,
    @Column(name = "customer_id", nullable = false, updatable = false)
    val customerId: String,
    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 16, updatable = false)
    val accountType: AccountType,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16, updatable = false)
    val status: AccountStatus,
    @Column(name = "timestamp", nullable = false, updatable = false)
    val timestamp: Instant,
)

enum class AccountType {
    MAIN,
    GOAL,
}
