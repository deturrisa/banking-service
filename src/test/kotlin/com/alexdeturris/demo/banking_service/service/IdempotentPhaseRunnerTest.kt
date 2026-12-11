package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import com.alexdeturris.demo.banking_service.entity.TransactionStatus as TransactionSnapshotStatus

@UnitTest
class IdempotentPhaseRunnerTest {
    private val transactionManager: PlatformTransactionManager = mock()
    private val snapshotRepository: TransactionSnapshotRepository = mock()
    private val transactionStatus: TransactionStatus = mock()

    private lateinit var runner: IdempotentPhaseRunner

    @BeforeEach
    fun setup() {
        whenever(transactionManager.getTransaction(any())).thenReturn(transactionStatus)

        runner =
            IdempotentPhaseRunner(
                transactionManager = transactionManager,
                snapshotRepository = snapshotRepository,
            )
    }

    @Test
    fun `Given no existing snapshot When idempotent runs Then work is executed inside a transaction`() {
        val requestId = UUID.randomUUID().toString()
        whenever(snapshotRepository.findByRequestId(requestId)).thenReturn(null)
        val workCalls = AtomicInteger(0)

        val result =
            runner.idempotent(
                requestId = requestId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                resolvePrevious = { error("should not resolve") },
            ) {
                runInPhase("create-main-account") {
                    workCalls.incrementAndGet()
                    "created"
                }
            }

        assertThat(result).isEqualTo("created")
        assertThat(workCalls.get()).isEqualTo(1)
        verify(transactionManager).getTransaction(any())
        verify(transactionManager).commit(transactionStatus)
    }

    @Test
    fun `Given existing snapshot for same operation When idempotent runs Then previous result is returned`() {
        val requestId = UUID.randomUUID().toString()
        val accountId = UUID.randomUUID()
        val existingSnapshot =
            snapshot(
                requestId = requestId,
                accountId = accountId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
            )
        whenever(snapshotRepository.findByRequestId(requestId)).thenReturn(existingSnapshot)
        val workCalls = AtomicInteger(0)

        val result =
            runner.idempotent(
                requestId = requestId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                resolvePrevious = { existing -> existing.accountId },
            ) {
                runInPhase("create-main-account") {
                    workCalls.incrementAndGet()
                    UUID.randomUUID()
                }
            }

        assertThat(result).isEqualTo(accountId)
        assertThat(workCalls.get()).isEqualTo(0)
        verify(transactionManager, never()).getTransaction(any())
    }

    @Test
    fun `Given existing snapshot for different operation When idempotent runs Then validation error is thrown`() {
        val requestId = UUID.randomUUID().toString()
        val existingSnapshot =
            snapshot(
                requestId = requestId,
                accountId = UUID.randomUUID(),
                operationType = OperationType.DEPOSIT,
            )
        whenever(snapshotRepository.findByRequestId(requestId)).thenReturn(existingSnapshot)

        val thrown =
            assertThrows<IllegalArgumentException> {
                runner.idempotent(
                    requestId = requestId,
                    operationType = OperationType.CREATE_MAIN_ACCOUNT,
                    resolvePrevious = { error("should not resolve") },
                ) {
                    runInPhase("create-main-account") { "should not run" }
                }
            }

        assertThat(thrown.message).contains("already used for DEPOSIT")
        verify(transactionManager, never()).getTransaction(any())
    }

    @Test
    fun `Given non-transactional phase When run is called Then work runs without opening a transaction`() {
        val workCalls = AtomicInteger(0)

        val result =
            runner.run(
                phaseIdentifier = "side-effect",
                transactional = false,
            ) {
                workCalls.incrementAndGet()
                "ok"
            }

        assertThat(result).isEqualTo("ok")
        assertThat(workCalls.get()).isEqualTo(1)
        verify(transactionManager, never()).getTransaction(any())
    }

    @Test
    fun `Given chained phases When alsoInPhase is used Then both phases run`() {
        val requestId = UUID.randomUUID().toString()
        whenever(snapshotRepository.findByRequestId(requestId)).thenReturn(null)
        val phases = mutableListOf<String>()

        val result =
            runner.idempotent(
                requestId = requestId,
                operationType = OperationType.CREATE_MAIN_ACCOUNT,
                resolvePrevious = { error("should not resolve") },
            ) {
                val created =
                    runInPhase("create-main-account") {
                        phases += "create"
                        "account-1"
                    }
                alsoInPhase("demo-log") {
                    phases += "log"
                }
                created
            }

        assertThat(result).isEqualTo("account-1")
        assertThat(phases).containsExactly("create", "log")
    }

    private fun snapshot(
        requestId: String,
        accountId: UUID,
        operationType: OperationType,
    ) = TransactionSnapshot(
        id = UUID.randomUUID(),
        type = TransactionType.CREDIT,
        accountId = accountId,
        amount = BigDecimal.ZERO,
        operationType = operationType,
        status = TransactionSnapshotStatus.COMPLETED,
        requestId = requestId,
        timestamp = Instant.now(),
    )
}
