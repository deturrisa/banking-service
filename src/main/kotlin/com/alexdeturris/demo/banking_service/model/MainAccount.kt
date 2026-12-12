package com.alexdeturris.demo.banking_service.model

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import java.time.Instant
import java.util.UUID

data class MainAccount(
    override val id: UUID,
    override val customerId: String,
    val accountNumber: String,
    override val status: AccountStatus,
    override val denomination: String,
    override val createdAt: Instant,
    override val updatedAt: Instant,
) : Account {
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
