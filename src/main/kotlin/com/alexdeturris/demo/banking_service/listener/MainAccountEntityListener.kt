package com.alexdeturris.demo.banking_service.listener

import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import jakarta.persistence.PostPersist
import jakarta.persistence.PostUpdate
import org.slf4j.LoggerFactory
import java.time.ZoneOffset

class MainAccountEntityListener {
    private val logger = LoggerFactory.getLogger(this::class.java)

    @PostPersist
    fun onPersist(entity: MainAccountEntity) = publish(entity)

    @PostUpdate
    fun onUpdate(entity: MainAccountEntity) = publish(entity)

    private fun publish(entity: MainAccountEntity) {
        val publishedAt = entity.updatedAt.atZone(ZoneOffset.UTC).toLocalDate()
        logger.info(
            "Pretending to publish account state snapshot to Datalake in Azure or AWS with partition: {}-{}-{}",
            publishedAt.year,
            publishedAt.monthValue,
            publishedAt.dayOfMonth,
        )
    }
}
