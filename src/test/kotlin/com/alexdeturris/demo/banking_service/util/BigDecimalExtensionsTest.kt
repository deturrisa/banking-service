package com.alexdeturris.demo.banking_service.util

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.math.BigDecimal

@UnitTest
class BigDecimalExtensionsTest {
    @Test
    fun `Given an amount with scale 0 When converting to money Then the amount is padded to scale 2`() {
        // Given
        val amount = BigDecimal("1000")

        // When
        val result = amount.toScale2()

        // Then
        assertThat(result).isEqualTo(BigDecimal("1000.00"))
    }

    @Test
    fun `Given an amount with scale 2 When converting to money Then the amount is unchanged`() {
        // Given
        val amount = BigDecimal("1000.00")

        // When
        val result = amount.toScale2()

        // Then
        assertThat(result).isEqualTo(BigDecimal("1000.00"))
    }

    @Test
    fun `Given an amount with more than two decimal places When converting to money Then an arithmetic exception is thrown instead of rounding`() {
        // Given
        val amount = BigDecimal("1000.001")

        // When / Then
        assertThrows<ArithmeticException> { amount.toScale2() }
        assertThat(amount.scale()).isEqualTo(3)
    }
}
