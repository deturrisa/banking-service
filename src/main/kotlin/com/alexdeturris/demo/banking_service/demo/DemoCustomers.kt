package com.alexdeturris.demo.banking_service.demo

data class DemoCustomer(
    val id: String,
    val name: String,
)

object DemoCustomers {
    val ariaWhitfield = DemoCustomer("4192057386", "Aria Whitfield")
    val marcusChen = DemoCustomer("8360174925", "Marcus Chen")
    val priyaRaman = DemoCustomer("2748519063", "Priya Raman")
    val tomasHalvorsen = DemoCustomer("5019364872", "Tomas Halvorsen")
    val nadiaOkafor = DemoCustomer("6984201537", "Nadia Okafor")
}
