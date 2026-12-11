package com.alexdeturris.demo.banking_service.model

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import java.time.Instant
import java.util.UUID

data class MainAccount(
    val id: UUID,
    val customerId: String,
    val accountNumber: String,
    val status: AccountStatus,
    val denomination: String,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(entity: MainAccountEntity) =
            with(entity) {
                MainAccount(
                    id = id,
                    customerId = customerId,
                    accountNumber = accountNumber,
                    status = status,
                    denomination = denomination,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                )
            }
    }
}
