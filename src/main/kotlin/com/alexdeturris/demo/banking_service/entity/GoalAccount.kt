package com.alexdeturris.demo.banking_service.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import java.util.UUID

@Entity
@Table(
    name = "goal_account",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_goal_account_account_number", columnNames = ["account_number"]),
    ],
)
class GoalAccount(
    @Id
    val id: UUID,
    @Column(name = "main_account_id", nullable = false, updatable = false)
    val mainAccountId: UUID,
    @Column(name = "account_number", nullable = false, length = 34)
    val accountNumber: String,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    val status: AccountStatus,
    @Column(name = "denomination", nullable = false, length = 3)
    val denomination: String,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
    @Column(name = "updated_at", nullable = false, updatable = false)
    var updatedAt: Instant,
)
