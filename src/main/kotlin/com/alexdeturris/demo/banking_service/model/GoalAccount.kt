package com.alexdeturris.demo.banking_service.model

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import java.time.Instant
import java.util.UUID

data class GoalAccount(
    override val id: UUID,
    override val customerId: String,
    val name: String?,
    val mainAccountId: UUID,
    override val status: AccountStatus,
    override val denomination: String,
    val requestId: String,
    override val createdAt: Instant,
    override val updatedAt: Instant,
) : Account {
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
                    requestId = requestId,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                )
            }
    }
}
