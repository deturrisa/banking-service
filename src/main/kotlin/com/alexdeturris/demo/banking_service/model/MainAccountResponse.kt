package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal

data class MainAccountResponse(
    val mainAccount: MainAccount,
    val balance: BigDecimal,
)
