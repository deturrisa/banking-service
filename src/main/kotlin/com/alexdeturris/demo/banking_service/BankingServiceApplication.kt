package com.alexdeturris.demo.banking_service

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class BankingServiceApplication

fun main(args: Array<String>) {
    runApplication<BankingServiceApplication>(*args)
}
