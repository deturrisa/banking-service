package com.alexdeturris.demo.banking_service.component

import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.RecordDoesNotExistException
import com.alexdeturris.demo.banking_service.model.ResolvedAccount
import com.alexdeturris.demo.banking_service.repository.GoalAccountRepository
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import org.springframework.stereotype.Component
import java.util.UUID

@Component
class AccountTypeResolver(
    private val mainAccountRepository: MainAccountRepository,
    private val goalAccountRepository: GoalAccountRepository,
) {
    fun resolve(accountId: UUID): ResolvedAccount? {
        mainAccountRepository.findById(accountId).orElse(null)?.let { return ResolvedAccount.Main(it) }
        goalAccountRepository.findById(accountId).orElse(null)?.let { return ResolvedAccount.Goal(it) }
        return null
    }

    fun lock(accountId: UUID) {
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
