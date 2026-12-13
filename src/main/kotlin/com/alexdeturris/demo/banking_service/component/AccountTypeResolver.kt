package com.alexdeturris.demo.banking_service.component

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
}
