package com.alexdeturris.demo.banking_service.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Entity
@Table(
    name = "main_account",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_main_account_customer_id", columnNames = ["customer_id"]),
        UniqueConstraint(name = "uk_main_account_account_number", columnNames = ["account_number"]),
    ],
)
class MainAccount(
    @Id
    val id: UUID,
    @Column(name = "customer_id", nullable = false, updatable = false)
    val customerId: UUID,
    @Column(name = "account_number", nullable = false, length = 34)
    val accountNumber: String,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    val status: AccountStatus,
    @Column(name = "balance", nullable = false, precision = 19, scale = 4)
    val balance: BigDecimal,
    @Column(name = "denomination", nullable = false, length = 3)
    val denomination: String,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
    @Column(name = "updated_at", nullable = false, updatable = false)
    var updatedAt: Instant,
)
