package com.alexdeturris.demo.banking_service.model

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import java.time.Instant
import java.util.UUID

interface Account {
    val id: UUID
    val customerId: String
    val status: AccountStatus
    val denomination: String
    val createdAt: Instant
    val updatedAt: Instant
}
