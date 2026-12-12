package com.alexdeturris.demo.banking_service.model

import java.time.Instant
import java.util.UUID

data class GoalAccountCloseRequest(
    val requestId: String,
    val goalAccountId: UUID,
    val customerId: String,
    val clientTimestamp: Instant,
)
