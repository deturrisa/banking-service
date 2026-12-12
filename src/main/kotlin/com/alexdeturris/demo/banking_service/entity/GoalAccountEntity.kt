package com.alexdeturris.demo.banking_service.entity

import com.alexdeturris.demo.banking_service.model.GoalAccountCreationRequest
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(
    name = "goal_account",
)
class GoalAccountEntity(
    @Id
    val id: UUID,
    @Column(name = "customer_id", nullable = false, updatable = false)
    val customerId: String,
    @Column(name = "account_name", nullable = true, updatable = false)
    val name: String?,
    @Column(name = "main_account_id", nullable = false, updatable = false)
    val mainAccountId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    val status: AccountStatus,
    @Column(name = "denomination", nullable = false, length = 3)
    val denomination: String,
    @Column(name = "request_id", nullable = false, length = 64, updatable = false)
    val requestId: String,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
    @Column(name = "updated_at", nullable = false, updatable = false)
    var updatedAt: Instant,
) {
    companion object {
        fun from(
            request: GoalAccountCreationRequest,
            timestamp: Instant,
        ) = with(request) {
            GoalAccountEntity(
                id = UUID.randomUUID(),
                customerId = customerId,
                name = name,
                mainAccountId = mainAccountId,
                status = AccountStatus.ACTIVE,
                denomination = denomination,
                requestId = requestId,
                createdAt = timestamp,
                updatedAt = timestamp,
            )
        }
    }
}
