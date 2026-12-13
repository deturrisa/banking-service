package com.alexdeturris.demo.banking_service.component

import com.alexdeturris.demo.banking_service.component.AccountNumberGenerator.Companion.ACCOUNT_NUMBER_LENGTH
import com.alexdeturris.demo.banking_service.util.UnitTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

@UnitTest
class AccountNumberGeneratorTest {
    private val generator = AccountNumberGenerator()

    @Test
    fun `Given an account number When it is generated Then it is digits in four groups with the configured length`() {
        // When
        val accountNumber = generator.generate()

        // Then
        assertThat(accountNumber).hasSize(ACCOUNT_NUMBER_LENGTH)
        assertThat(accountNumber).matches("\\d{4}-\\d{4}-\\d{4}-\\d{4}")
    }

    @Test
    fun `Given the generator When account numbers are generated Then they are distinct`() {
        // When
        val accountNumbers = List(100) { generator.generate() }

        // Then
        assertThat(accountNumbers).doesNotHaveDuplicates()
    }
}
