package com.alexdeturris.demo.banking_service.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "customer")
class CustomerEntity(
    @Id
    @Column(name = "id", nullable = false, length = 10)
    val id: String,
    @Column(name = "name", nullable = false)
    val name: String,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
    @Column(name = "updated_at", nullable = false, updatable = false)
    var updatedAt: Instant,
)
