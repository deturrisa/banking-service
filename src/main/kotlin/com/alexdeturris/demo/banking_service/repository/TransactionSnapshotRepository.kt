package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface TransactionSnapshotRepository : JpaRepository<TransactionSnapshot, UUID> {
    fun findByRequestId(requestId: String): TransactionSnapshot?

    fun findByRequestIdAndOperationType(
        requestId: String,
        operationType: OperationType,
    ): TransactionSnapshot?

    fun findAllByAccountId(accountId: UUID): List<TransactionSnapshot>

    fun findAllByAccountIdIn(accountIds: Collection<UUID>): List<TransactionSnapshot>
}
