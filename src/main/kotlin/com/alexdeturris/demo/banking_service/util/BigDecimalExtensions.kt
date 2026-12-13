package com.alexdeturris.demo.banking_service.util

import java.math.BigDecimal
import java.math.RoundingMode

fun BigDecimal.toScale2(): BigDecimal = setScale(2, RoundingMode.UNNECESSARY)
