package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class GoalAccountCreationRequest(
    val requestId: String,
    val customerId: String,
    val mainAccountId: UUID,
    val name: String?,
    val denomination: String,
    val initialBalance: BigDecimal?,
    val clientTimestamp: Instant,
)
