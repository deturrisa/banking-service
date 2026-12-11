package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal
import java.time.Instant

data class MainAccountCreationRequest(
    val requestId: String,
    val customerId: String,
    val denomination: String = "PHP",
    val clientTimestamp: Instant,
    val amount: BigDecimal?,
)
