package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class WithdrawRequest(
    override val requestId: String,
    override val customerId: String,
    override val accountId: UUID,
    override val amount: BigDecimal,
    override val clientTimestamp: Instant,
) : TransactionRequest
