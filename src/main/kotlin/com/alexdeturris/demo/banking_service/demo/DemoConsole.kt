package com.alexdeturris.demo.banking_service.demo

import org.springframework.boot.ApplicationArguments
import org.springframework.stereotype.Component

@Component
class DemoConsole(
    private val applicationArguments: ApplicationArguments,
) {
    fun banner(
        title: String,
        subtitle: String,
    ) {
        println()
        println(RULE)
        println(title)
        println(subtitle)
        println(RULE)
    }

    fun case(
        number: Int,
        label: String,
    ) {
        Thread.sleep(DemoArguments.casePauseMillis(applicationArguments.nonOptionArgs))
        println()
        println(RULE)
        println("CASE $number: $label")
        println(RULE)
    }

    fun detail(
        label: String,
        value: String,
    ) {
        println("  ${label.padEnd(LABEL_WIDTH)}: $value")
    }
}

private const val RULE_WIDTH = 78
private val RULE = "=".repeat(RULE_WIDTH)
private const val LABEL_WIDTH = 9
