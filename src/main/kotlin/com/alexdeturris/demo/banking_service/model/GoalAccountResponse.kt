package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal

data class GoalAccountResponse(
    val goalAccount: GoalAccount,
    val balance: BigDecimal,
)
