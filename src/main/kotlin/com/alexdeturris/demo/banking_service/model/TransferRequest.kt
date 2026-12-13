package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class TransferRequest(
    val requestId: String,
    val customerId: String,
    val denomination: String,
    val sourceAccountId: UUID,
    val destinationAccountId: UUID,
    val amount: BigDecimal,
    val clientTimestamp: Instant,
)
