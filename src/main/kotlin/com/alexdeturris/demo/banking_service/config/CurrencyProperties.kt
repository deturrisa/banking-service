package com.alexdeturris.demo.banking_service.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "banking.currency")
data class CurrencyProperties(
    val base: String,
    val mainAccountSupported: List<String>,
    val goalAccountSupported: List<String>,
)
