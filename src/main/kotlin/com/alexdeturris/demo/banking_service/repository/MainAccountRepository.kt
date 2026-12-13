package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface MainAccountRepository : JpaRepository<MainAccountEntity, UUID> {
    fun findByRequestId(requestId: String): MainAccountEntity?

    fun existsByCustomerId(customerId: String): Boolean

    fun findByCustomerId(customerId: String): MainAccountEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM MainAccountEntity m WHERE m.id = :id")
    fun lockById(
        @Param("id") id: UUID,
    ): MainAccountEntity?
}
