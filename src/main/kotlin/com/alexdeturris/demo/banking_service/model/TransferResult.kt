package com.alexdeturris.demo.banking_service.model

import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot

data class TransferResult(
    val debit: TransactionSnapshot,
    val credit: TransactionSnapshot,
)
