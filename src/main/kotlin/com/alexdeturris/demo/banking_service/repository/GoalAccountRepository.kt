package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface GoalAccountRepository : JpaRepository<GoalAccountEntity, UUID> {
    fun countByMainAccountIdAndStatus(
        mainAccountId: UUID,
        status: AccountStatus,
    ): Int

    fun findByRequestId(requestId: String): GoalAccountEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM GoalAccountEntity g WHERE g.id = :id")
    fun findByIdForUpdate(@Param("id") id: UUID): GoalAccountEntity?
}
