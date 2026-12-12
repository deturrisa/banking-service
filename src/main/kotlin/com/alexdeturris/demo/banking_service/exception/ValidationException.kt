package com.alexdeturris.demo.banking_service.exception

class ValidationException(
    val errorCode: String,
    override val message: String,
) : RuntimeException(message)
