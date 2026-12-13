package com.alexdeturris.demo.banking_service.component

import org.springframework.stereotype.Component
import java.security.SecureRandom

@Component
class AccountNumberGenerator {
    private val random = SecureRandom()

    fun generate(): String {
        val body =
            buildString {
                repeat(BODY_LENGTH) { append(random.nextInt(DIGIT_BOUND)) }
            }
        return body + checkDigit(body)
    }

    fun isValid(accountNumber: String): Boolean =
        accountNumber.length == ACCOUNT_NUMBER_LENGTH &&
            accountNumber.all { it in DIGITS } &&
            luhnSum(accountNumber, doubleRightmost = false) % DIGIT_BOUND == 0

    private fun checkDigit(body: String): Char {
        val remainder = luhnSum(body, doubleRightmost = true) % DIGIT_BOUND
        return ((DIGIT_BOUND - remainder) % DIGIT_BOUND).digitToChar()
    }

    private fun luhnSum(
        digits: String,
        doubleRightmost: Boolean,
    ): Int {
        var sum = 0
        var double = doubleRightmost
        for (index in digits.indices.reversed()) {
            var value = digits[index] - '0'
            if (double) {
                value *= 2
                if (value > 9) {
                    value -= 9
                }
            }
            sum += value
            double = !double
        }
        return sum
    }

    companion object {
        const val ACCOUNT_NUMBER_LENGTH = 16

        private const val BODY_LENGTH = ACCOUNT_NUMBER_LENGTH - 1
        private const val DIGIT_BOUND = 10
        private val DIGITS = '0'..'9'
    }
}
