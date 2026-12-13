package com.alexdeturris.demo.banking_service.entity

import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator
import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator.Companion.ACCOUNT_NUMBER_LENGTH
import com.alexdeturris.demo.banking_service.listener.MainAccountEntityListener
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@EntityListeners(MainAccountEntityListener::class)
@Table(
    name = "main_account",
)
class MainAccountEntity(
    @Id
    val id: UUID,
    @Column(name = "customer_id", nullable = false, updatable = false)
    val customerId: String,
    @Column(name = "account_number", nullable = false, length = ACCOUNT_NUMBER_LENGTH, unique = true)
    val accountNumber: String,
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
            request: MainAccountCreationRequest,
            timestamp: Instant,
        ) = with(request) {
            MainAccountEntity(
                id = UUID.randomUUID(),
                customerId = customerId,
                accountNumber = AccountNumberGenerator().generate(),
                status = AccountStatus.ACTIVE,
                denomination = denomination,
                requestId = requestId,
                createdAt = timestamp,
                updatedAt = timestamp,
            )
        }
    }
}
