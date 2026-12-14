package com.alexdeturris.demo.banking_service

import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationStartedEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class StartupLoggingListener {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @EventListener
    fun onApplicationStarted(event: ApplicationStartedEvent) {
        logger.info(STARTUP_MESSAGE)
    }

    companion object {
        private const val STARTUP_MESSAGE = "Starting Alex's banking-service application"
    }
}
