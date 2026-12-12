package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.GoalAccountEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface GoalAccountRepository : JpaRepository<GoalAccountEntity, UUID> {
    fun countByMainAccountId(mainAccountId: UUID): Long

    fun findByRequestId(requestId: String): GoalAccountEntity?
}
