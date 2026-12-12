package com.alexdeturris.demo.banking_service.exception

enum class ErrorCode(
    val code: String,
) {
    CUSTOMER_NOT_FOUND("ERROR_BS_01"),
    IDEMPOTENCY_KEY_CONFLICT("ERROR_BS_02"),
    CUSTOMER_ALREADY_HAS_MAIN_ACCOUNT("ERROR_BS_03"),
    MAIN_ACCOUNT_NOT_FOUND("ERROR_BS_04"),
    MAIN_ACCOUNT_INVALID_OWNERSHIP("ERROR_BS_05"),
    GOAL_ACCOUNT_LIMIT_REACHED("ERROR_BS_06"),
}
