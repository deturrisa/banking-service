package com.alexdeturris.demo.banking_service.exception

enum class ErrorCode(
    val code: String,
) {
    CUSTOMER_NOT_FOUND("ERROR_BS_01"),
}
