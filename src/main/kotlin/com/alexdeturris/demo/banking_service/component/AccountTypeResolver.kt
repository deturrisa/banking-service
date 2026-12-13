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
        logger.debug("Resolving account type for account: {}", accountId)
        mainAccountRepository.findById(accountId).orElse(null)?.let {
            logger.debug("Account {} resolved as main account", accountId)
            return ResolvedAccount.Main(it)
        }
        goalAccountRepository.findById(accountId).orElse(null)?.let {
            logger.debug("Account {} resolved as goal account", accountId)
            return ResolvedAccount.Goal(it)
        }
        logger.debug("Account {} could not be resolved", accountId)
        return null
    }

    fun lock(accountId: UUID) {
        logger.debug("Acquiring lock on account: {}", accountId)
        when (resolve(accountId)) {
            is ResolvedAccount.Main -> {
                mainAccountRepository.lockById(accountId)
            }

            is ResolvedAccount.Goal -> {
                goalAccountRepository.lockById(accountId)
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
