package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.model.MainAccount
import org.springframework.stereotype.Service
import java.math.BigDecimal

@Service
class TransactionService {
    fun postMainAccountCreationTransaction(
        requestId: String,
        account: MainAccount,
        amount: BigDecimal?,
    ) {
        TODO("Not yet implemented")
    }
}
