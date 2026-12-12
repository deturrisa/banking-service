package com.alexdeturris.demo.banking_service.repository

import com.alexdeturris.demo.banking_service.entity.CustomerEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface CustomerRepository : JpaRepository<CustomerEntity, String>
