package com.alexdeturris.demo.banking_service.exception

class IdempotencyConflictException(
    val errorCode: String,
    override val message: String,
) : RuntimeException(message)
