package com.alexdeturris.demo.banking_service.util

private const val VISIBLE_CUSTOMER_ID_LENGTH = 4
private const val MASKED_CUSTOMER_ID = "****"

fun String.maskCustomerId(): String =
    if (length <= VISIBLE_CUSTOMER_ID_LENGTH) {
        MASKED_CUSTOMER_ID
    } else {
        take(VISIBLE_CUSTOMER_ID_LENGTH) + MASKED_CUSTOMER_ID
    }
