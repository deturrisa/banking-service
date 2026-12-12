package com.alexdeturris.demo.banking_service.model

import java.time.Instant

interface AccountCreationRequest {
    val requestId: String
    val customerId: String
    val denomination: String
    val clientTimestamp: Instant
}
