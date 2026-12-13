package com.alexdeturris.demo.banking_service.demo

object DemoArguments {
    private const val HAPPY = "happy"
    private const val UNHAPPY = "unhappy"
    private const val DEFAULT_CASE_PAUSE_MILLIS = 1000L

    fun runsHappy(args: Collection<String>): Boolean = UNHAPPY !in args

    fun runsUnhappy(args: Collection<String>): Boolean = UNHAPPY in args

    fun casePauseMillis(args: Collection<String>): Long =
        args.firstOrNull { it.toLongOrNull() != null }?.toLong() ?: DEFAULT_CASE_PAUSE_MILLIS
}
