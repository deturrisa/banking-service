package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
class BalanceService(
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
    private val validationService: ValidationService,
) {
    fun getMainAccountBalanceWithOwnershipCheck(
        mainAccountId: UUID,
        customerId: String,
    ): BigDecimal {
        validationService.validateMainAccountOwnership(mainAccountId, customerId)
        return getMainAccountBalance(mainAccountId)
    }

    fun getMainAccountBalance(mainAccountId: UUID): BigDecimal =
        transactionSnapshotRepository
            .findAllByAccountId(mainAccountId)
            .fold(BigDecimal.ZERO) { balance, snapshot ->
                when (snapshot.type) {
                    TransactionType.CREDIT -> balance.add(snapshot.amount)
                    TransactionType.DEBIT -> balance.subtract(snapshot.amount)
                }
            }
}
