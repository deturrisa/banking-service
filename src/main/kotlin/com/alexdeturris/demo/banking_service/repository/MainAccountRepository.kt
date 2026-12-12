package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface MainAccountRepository : JpaRepository<MainAccountEntity, UUID> {
    fun findByRequestId(requestId: String): MainAccountEntity?

    fun existsByCustomerId(customerId: String): Boolean

    fun existsByIdAndCustomerId(
        id: UUID,
        customerId: String,
    ): Boolean
}
