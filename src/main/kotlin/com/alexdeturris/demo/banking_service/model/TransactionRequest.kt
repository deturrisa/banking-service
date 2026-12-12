package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

interface TransactionRequest {
    val requestId: String
    val customerId: String
    val accountId: UUID
    val amount: BigDecimal
    val clientTimestamp: Instant
}
