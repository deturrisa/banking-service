package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface TransactionSnapshotRepository : JpaRepository<TransactionSnapshot, UUID> {
    fun findAllByRequestId(requestId: String): List<TransactionSnapshot>

    fun findAllByRequestIdAndOperationType(
        requestId: String,
        operationType: OperationType,
    ): List<TransactionSnapshot>

    fun findAllByAccountId(accountId: UUID): List<TransactionSnapshot>

    fun findAllByAccountIdIn(accountIds: Collection<UUID>): List<TransactionSnapshot>
}
