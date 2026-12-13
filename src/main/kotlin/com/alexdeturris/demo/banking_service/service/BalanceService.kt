package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.toScale2
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.math.BigDecimal
import java.util.UUID

@Service
class BalanceService(
    private val transactionSnapshotRepository: TransactionSnapshotRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    fun getMainAccountBalance(mainAccountId: UUID): BigDecimal {
        logger.debug("Deriving balance for main account: {}", mainAccountId)
        return balanceOf(transactionSnapshotRepository.findAllByAccountId(mainAccountId))
    }

    fun getGoalAccountBalance(goalAccountId: UUID): BigDecimal {
        logger.debug("Deriving balance for goal account: {}", goalAccountId)
        return balanceOf(transactionSnapshotRepository.findAllByAccountId(goalAccountId))
    }

    fun getGoalAccountBalances(goalAccountIds: List<UUID>): Map<UUID, BigDecimal> {
        if (goalAccountIds.isEmpty()) {
            logger.debug("No goal accounts supplied, returning empty balances")
            return emptyMap()
        }
        logger.debug("Deriving balances for {} goal accounts", goalAccountIds.size)
        val balancesByAccount =
            transactionSnapshotRepository
                .findAllByAccountIdIn(goalAccountIds)
                .groupBy(TransactionSnapshot::accountId)
                .mapValues { (_, snapshots) -> balanceOf(snapshots) }
        return goalAccountIds.associateWith { accountId ->
            balancesByAccount[accountId] ?: BigDecimal.ZERO.toScale2()
        }
    }

    private fun balanceOf(snapshots: List<TransactionSnapshot>): BigDecimal =
        snapshots
            .fold(BigDecimal.ZERO) { balance, snapshot ->
                when (snapshot.type) {
                    TransactionType.CREDIT -> balance.add(snapshot.amount)
                    TransactionType.DEBIT -> balance.subtract(snapshot.amount)
                }
            }.toScale2()
}
