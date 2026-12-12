package com.alexdeturris.demo.banking_service.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "banking.goal-account")
data class GoalAccountProperties(
    val limitPerMainAccount: Int,
)
