package com.alexdeturris.demo.banking_service.component

import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.model.ResolvedAccount
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class AccountTypeResolver(
    private val mainAccountRepository: MainAccountRepository,
    private val goalAccountRepository: GoalAccountRepository,
) {
    private val logger = LoggerFactory.getLogger(this::class.java)

    fun resolve(accountId: UUID): ResolvedAccount? {
        mainAccountRepository.findById(accountId).orElse(null)?.let { return ResolvedAccount.Main(it) }
        goalAccountRepository.findById(accountId).orElse(null)?.let { return ResolvedAccount.Goal(it) }
        return null
    }

    fun lock(accountId: UUID) {
        when (resolve(accountId)) {
            is ResolvedAccount.Main -> {
                mainAccountRepository.lockById(accountId)
                logger.debug("Lock acquired on main account: $accountId")
            }

            is ResolvedAccount.Goal -> {
                goalAccountRepository.lockById(accountId)
                logger.debug("Lock acquired on goal account: $accountId")
            }

            null -> {
                throw RecordDoesNotExistException(
                    errorCode = ErrorCode.ACCOUNT_NOT_FOUND.code,
                    message = "Account '$accountId' does not exist",
                )
            }
        }
    }
}
