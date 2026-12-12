package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal
import java.time.Instant

data class MainAccountCreationRequest(
    override val requestId: String,
    override val customerId: String,
    override val denomination: String = "PHP",
    override val clientTimestamp: Instant,
    val amount: BigDecimal?,
) : AccountCreationRequest
