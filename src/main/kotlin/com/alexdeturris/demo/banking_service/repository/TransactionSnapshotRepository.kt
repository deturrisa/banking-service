package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID

@Repository
interface TransactionSnapshotRepository : JpaRepository<TransactionSnapshot, UUID> {
    fun findAllByRequestId(requestId: String): List<TransactionSnapshot>

    fun findAllByRequestIdAndOperationType(
        requestId: String,
        operationType: OperationType,
    ): List<TransactionSnapshot>

    fun findAllByAccountId(accountId: UUID): List<TransactionSnapshot>

    @Query(
        """
        SELECT SUM(CASE WHEN snapshot.type = com.alexdeturris.demo.banking_service.entity.TransactionType.CREDIT
                        THEN snapshot.amount
                        ELSE -snapshot.amount END)
        FROM TransactionSnapshot snapshot
        WHERE snapshot.accountId = :accountId
        """,
    )
    fun sumBalanceByAccountId(
        @Param("accountId") accountId: UUID,
    ): BigDecimal?

    @Query(
        """
        SELECT snapshot.accountId AS accountId,
               SUM(CASE WHEN snapshot.type = com.alexdeturris.demo.banking_service.entity.TransactionType.CREDIT
                        THEN snapshot.amount
                        ELSE -snapshot.amount END) AS balance
        FROM TransactionSnapshot snapshot
        WHERE snapshot.accountId IN :accountIds
        GROUP BY snapshot.accountId
        """,
    )
    fun sumBalancesByAccountIds(
        @Param("accountIds") accountIds: Collection<UUID>,
    ): List<AccountBalance>
}

interface AccountBalance {
    val accountId: UUID
    val balance: BigDecimal
}
