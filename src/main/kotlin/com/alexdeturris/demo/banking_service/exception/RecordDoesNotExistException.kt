package com.alexdeturris.demo.banking_service.exception

class RecordDoesNotExistException(
    val errorCode: String,
    override val message: String,
) : RuntimeException(message)
