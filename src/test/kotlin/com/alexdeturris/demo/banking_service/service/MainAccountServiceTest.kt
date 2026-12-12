package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.AccountStatus
import com.alexdeturris.demo.banking_service.entity.MainAccountEntity
import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.exception.ErrorCode
import com.alexdeturris.demo.banking_service.exception.IdempotencyConflictException
import com.alexdeturris.demo.banking_service.model.MainAccount
import com.alexdeturris.demo.banking_service.model.MainAccountCreationRequest
import com.alexdeturris.demo.banking_service.repository.MainAccountRepository
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.anyOrNull
import com.nhaarman.mockitokotlin2.doThrow
import com.nhaarman.mockitokotlin2.eq
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@UnitTest
class MainAccountServiceTest {
    private val clock: Clock = mock()

    private val repository: MainAccountRepository = mock()

    private val transactionService: TransactionService = mock()

    private val validationService: ValidationService = mock()

    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val idempotentExecutor = IdempotentExecutor(transactionSnapshotRepository)

    private val service: MainAccountService by lazy {
        MainAccountService(
            clock = clock,
            repository = repository,
            transactionService = transactionService,
            validationService = validationService,
            idempotentExecutor = idempotentExecutor,
        )
    }

    private val timestamp = Instant.parse("2027-01-01T00:00:00Z")

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(timestamp)
    }

    @Test
    fun `Given a valid account creation request with no amount When request is sent Then account is created`() {
        // Given
        val customerId = getRandomCustomerId()
        val requestId = UUID.randomUUID().toString()
        val request =
            MainAccountCreationRequest(
                requestId = requestId,
                customerId = customerId,
                denomination = "PHP",
                clientTimestamp = Instant.now(),
                amount = null,
            )

        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<MainAccountEntity>(0) }

        // When
        service.create(request).run {
            // Then
            assertTrue(id.toString().isNotEmpty())
            assertTrue(accountNumber.isNotEmpty())
            assertThat(status).isEqualTo(AccountStatus.ACTIVE)
            assertEquals(customerId, customerId)
            assertEquals(AccountStatus.ACTIVE, status)
            assertEquals("PHP", denomination)

            verify(transactionService).postMainAccountCreationTransaction(requestId, this, null)
        }
    }

    @Test
    fun `Given a valid account creation request with an amount When request is sent Then account is created`() {
        // Given
        val customerId = getRandomCustomerId()
        val requestId = UUID.randomUUID().toString()
        val request =
            MainAccountCreationRequest(
                requestId = requestId,
                customerId = customerId,
                denomination = "PHP",
                clientTimestamp = Instant.now(),
                amount = BigDecimal("10000"),
            )

        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<MainAccountEntity>(0) }

        // When
        service.create(request).run {
            // Then
            assertTrue(id.toString().isNotEmpty())
            assertTrue(accountNumber.isNotEmpty())
            assertThat(status).isEqualTo(AccountStatus.ACTIVE)
            assertEquals(customerId, customerId)
            assertEquals(AccountStatus.ACTIVE, status)
            assertEquals("PHP", denomination)

            verify(transactionService).postMainAccountCreationTransaction(requestId, this, BigDecimal("10000"))
        }
    }

    @Test
    fun `Given the ledger write fails When account creation runs Then the account creation rolls back entirely`() {
        // Given
        val customerId = getRandomCustomerId()
        val requestId = UUID.randomUUID().toString()
        val amount = BigDecimal("10000")
        val request =
            MainAccountCreationRequest(
                requestId = requestId,
                customerId = customerId,
                denomination = "PHP",
                clientTimestamp = Instant.now(),
                amount = amount,
            )

        val ledgerFailure = RuntimeException("Ledger write failed")

        whenever(repository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<MainAccountEntity>(0) }

        doThrow(ledgerFailure)
            .whenever(transactionService)
            .postMainAccountCreationTransaction(eq(requestId), any(), eq(amount))

        // When / Then
        val thrown = assertThrows<RuntimeException> { service.create(request) }

        assertThat(thrown).isSameAs(ledgerFailure)
        verify(repository).save(any())
        verify(transactionService).postMainAccountCreationTransaction(eq(requestId), any(), eq(amount))
    }

    @Test
    fun `Given a repeated requestId for account creation When request is sent Then the original result is returned`() {
        // Given
        val requestId = UUID.randomUUID().toString()
        val request =
            MainAccountCreationRequest(
                requestId = requestId,
                customerId = getRandomCustomerId(),
                denomination = "PHP",
                clientTimestamp = Instant.now(),
                amount = BigDecimal("10000"),
            )
        val existingEntity = MainAccountEntity.from(request, timestamp)
        whenever(repository.findByRequestId(requestId)).thenReturn(existingEntity)

        // When
        val result = service.create(request)

        // Then
        assertThat(result).isEqualTo(MainAccount.from(existingEntity))
        verify(repository, never()).save(any())
        verify(transactionService, never()).postMainAccountCreationTransaction(any(), any(), anyOrNull())
    }

    @Test
    fun `Given a requestId used for a different operation When request is sent throw validation error`() {
        // Given
        val requestId = UUID.randomUUID().toString()
        val request =
            MainAccountCreationRequest(
                requestId = requestId,
                customerId = getRandomCustomerId(),
                denomination = "PHP",
                clientTimestamp = Instant.now(),
                amount = BigDecimal("10000"),
            )
        val existingSnapshot =
            TransactionSnapshot(
                id = UUID.randomUUID(),
                type = TransactionType.DEBIT,
                accountId = UUID.randomUUID(),
                amount = BigDecimal("500"),
                operationType = OperationType.DEPOSIT,
                status = TransactionStatus.COMPLETED,
                requestId = requestId,
                timestamp = timestamp,
            )
        whenever(transactionSnapshotRepository.findByRequestId(requestId)).thenReturn(existingSnapshot)

        // When
        val thrown = assertThrows<IdempotencyConflictException> { service.create(request) }

        // Then
        assertThat(thrown.errorCode).isEqualTo(ErrorCode.IDEMPOTENCY_KEY_CONFLICT.code)
        assertThat(thrown.message).contains(requestId, OperationType.DEPOSIT.name)
        verify(repository, never()).save(any())
        verify(transactionService, never()).postMainAccountCreationTransaction(any(), any(), anyOrNull())
    }

    private fun getRandomCustomerId() = (1..10).map { ('0'..'9').random() }.joinToString("")
}
