package com.alexdeturris.demo.banking_service.demo

import org.springframework.boot.ApplicationArguments
import java.time.Duration

object DemoArguments {
    private const val CASE_OPTION = "case"
    private const val CASE_DELAY_OPTION = "case-delay"
    private const val HAPPY = "happy"
    private const val UNHAPPY = "unhappy"
    private val DEFAULT_CASE_DELAY = Duration.ofSeconds(1)

    fun runsHappy(args: ApplicationArguments): Boolean = selectedCase(args) == HAPPY

    fun runsUnhappy(args: ApplicationArguments): Boolean = selectedCase(args) == UNHAPPY

    fun caseDelay(args: ApplicationArguments): Duration =
        args
            .getOptionValues(CASE_DELAY_OPTION)
            ?.firstOrNull()
            ?.toLongOrNull()
            ?.let { Duration.ofSeconds(it) }
            ?: DEFAULT_CASE_DELAY

    private fun selectedCase(args: ApplicationArguments): String =
        args.getOptionValues(CASE_OPTION)?.firstOrNull() ?: HAPPY
}
