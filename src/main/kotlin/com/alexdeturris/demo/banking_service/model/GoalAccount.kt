package com.alexdeturris.demo.banking_service.model

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import java.time.Instant
import java.util.UUID

data class GoalAccount(
    val id: UUID,
    val customerId: String,
    val name: String?,
    val mainAccountId: UUID,
    val status: AccountStatus,
    val denomination: String,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(entity: GoalAccountEntity) =
            with(entity) {
                GoalAccount(
                    id = id,
                    customerId = customerId,
                    name = name,
                    mainAccountId = mainAccountId,
                    status = status,
                    denomination = denomination,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                )
            }
    }
}
