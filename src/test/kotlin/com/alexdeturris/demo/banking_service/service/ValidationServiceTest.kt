package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.util.UnitTest
import org.junit.jupiter.api.Test

@UnitTest
class ValidationServiceTest {
    @Test
    fun `Given a customer that does not exist When main account creation request is sent Then exception thrown`() {
    }

    @Test
    fun `Given a customer that already has a main account When request is sent Then creation is rejected`() {}
}
