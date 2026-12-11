package com.alexdeturris.demo.banking_service.util

import org.junit.jupiter.api.Tag

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@Tag("unit")
annotation class UnitTest
