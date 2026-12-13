package com.alexdeturris.demo.banking_service.model

import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import java.util.UUID

sealed interface ResolvedAccount {
    val id: UUID
    val customerId: String
    val denomination: String

    data class Main(
        val account: MainAccountEntity,
    ) : ResolvedAccount {
        override val id: UUID = account.id
        override val customerId: String = account.customerId
        override val denomination: String = account.denomination
    }

    data class Goal(
        val account: GoalAccountEntity,
    ) : ResolvedAccount {
        override val id: UUID = account.id
        override val customerId: String = account.customerId
        override val denomination: String = account.denomination
    }
}
