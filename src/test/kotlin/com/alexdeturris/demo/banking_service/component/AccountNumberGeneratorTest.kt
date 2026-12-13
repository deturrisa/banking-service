package com.alexdeturris.demo.banking_service.component

import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator.Companion.ACCOUNT_NUMBER_LENGTH
import com.alexdeturris.demo.banking_service.util.UnitTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

@UnitTest
class AccountNumberGeneratorTest {
    private val generator = AccountNumberGenerator()

    @Test
    fun `Given a generated account number When it is generated Then it is numeric and the configured length`() {
        // When
        val accountNumber = generator.generate()

        // Then
        assertThat(accountNumber).hasSize(ACCOUNT_NUMBER_LENGTH)
        assertThat(accountNumber).containsOnlyDigits()
    }

    @Test
    fun `Given a generated account number When it is validated Then it passes the Luhn check`() {
        // Given
        val accountNumber = generator.generate()

        // When
        val valid = generator.isValid(accountNumber)

        // Then
        assertThat(valid).isTrue()
    }

    @Test
    fun `Given a known Luhn valid account number When it is validated Then it passes the Luhn check`() {
        // When
        val valid = generator.isValid("4539578763621486")

        // Then
        assertThat(valid).isTrue()
    }

    @Test
    fun `Given a generated account number with a single mistyped digit When it is validated Then it fails the Luhn check`() {
        // Given
        val accountNumber = generator.generate()
        val mistyped = accountNumber.dropLast(1) + if (accountNumber.last() == '0') '1' else '0'

        // When
        val valid = generator.isValid(mistyped)

        // Then
        assertThat(valid).isFalse()
    }

    @Test
    fun `Given an account number containing a non digit When it is validated Then it is rejected`() {
        // Given
        val accountNumber = generator.generate().dropLast(1) + "A"

        // When
        val valid = generator.isValid(accountNumber)

        // Then
        assertThat(valid).isFalse()
    }

    @Test
    fun `Given an account number of the wrong length When it is validated Then it is rejected`() {
        // When
        val tooShort = generator.isValid("123")
        val tooLong = generator.isValid(generator.generate() + "0")

        // Then
        assertThat(tooShort).isFalse()
        assertThat(tooLong).isFalse()
    }

    @Test
    fun `Given many generated account numbers When they are generated Then they are distinct`() {
        // When
        val accountNumbers = (1..100).map { generator.generate() }

        // Then
        assertThat(accountNumbers).doesNotHaveDuplicates()
    }
}
