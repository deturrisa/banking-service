package com.alexdeturris.demo.banking_service.component

import java.security.SecureRandom

// Would recommend luhn's algorithm here but for simplicity we just generate a random string
class AccountNumberGenerator {
    fun generate(): String =
        List(ACCOUNT_NUMBER_BODY_LENGTH) { secureRandom.nextInt(10) }
            .chunked(ACCOUNT_NUMBER_GROUP_LENGTH)
            .joinToString("-") { group -> group.joinToString("") }

    companion object {
        const val ACCOUNT_NUMBER_LENGTH = 19
        private const val ACCOUNT_NUMBER_BODY_LENGTH = 16
        private const val ACCOUNT_NUMBER_GROUP_LENGTH = 4
        private val secureRandom = SecureRandom()
    }
}
