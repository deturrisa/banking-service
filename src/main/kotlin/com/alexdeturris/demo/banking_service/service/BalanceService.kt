package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.toScale2
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
class BalanceService(
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
) {
    fun getMainAccountBalance(mainAccountId: UUID): BigDecimal = balanceOf(mainAccountId)

    fun getGoalAccountBalance(goalAccountId: UUID): BigDecimal = balanceOf(goalAccountId)

    fun getGoalAccountBalances(goalAccountIds: List<UUID>): Map<UUID, BigDecimal> {
        if (goalAccountIds.isEmpty()) return emptyMap()
        val balancesByAccount =
            transactionSnapshotRepository
                .sumBalancesByAccountIds(goalAccountIds)
                .associate { it.accountId to it.balance }
        return goalAccountIds.associateWith { accountId ->
            (balancesByAccount[accountId] ?: BigDecimal.ZERO).toScale2()
        }
    }

    private fun balanceOf(accountId: UUID): BigDecimal =
        (transactionSnapshotRepository.sumBalanceByAccountId(accountId) ?: BigDecimal.ZERO).toScale2()
}
