package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class GoalAccountCreationRequest(
    override val requestId: String,
    override val customerId: String,
    val mainAccountId: UUID,
    val name: String?,
    override val denomination: String,
    val initialBalance: BigDecimal?,
    override val clientTimestamp: Instant,
) : AccountCreationRequest
