package com.alexdeturris.demo.banking_service.model

import java.math.BigDecimal

data class CustomerAccounts(
    val mainAccount: MainAccountResponse,
    val goalAccounts: List<GoalAccountResponse>,
    val totalBalance: BigDecimal,
)
