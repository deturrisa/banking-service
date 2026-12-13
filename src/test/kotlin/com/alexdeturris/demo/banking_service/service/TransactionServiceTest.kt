package com.alexdeturris.demo.banking_service.service

import com.alexdeturris.demo.banking_service.entity.OperationType
import com.alexdeturris.demo.banking_service.entity.TransactionSnapshot
import com.alexdeturris.demo.banking_service.entity.TransactionStatus
import com.alexdeturris.demo.banking_service.entity.TransactionType
import com.alexdeturris.demo.banking_service.model.GoalAccount
import com.alexdeturris.demo.banking_service.repository.TransactionSnapshotRepository
import com.alexdeturris.demo.banking_service.util.TestFixtures.TIMESTAMP
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountCreationRequest
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateGoalAccountEntity
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateMainAccount
import com.alexdeturris.demo.banking_service.util.TestFixtures.generateRequestId
import com.alexdeturris.demo.banking_service.util.UnitTest
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import com.nhaarman.mockitokotlin2.whenever
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.argThat
import org.mockito.Mockito.mock
import java.math.BigDecimal
import java.time.Clock
import java.util.UUID

@UnitTest
class TransactionServiceTest {
    private val clock: Clock = mock()

    private val transactionSnapshotRepository: TransactionSnapshotRepository = mock()

    private val service: TransactionService by lazy {
        TransactionService(
            clock = clock,
            transactionSnapshotRepository = transactionSnapshotRepository,
        )
    }

    @BeforeEach
    fun setup() {
        whenever(clock.instant()).thenReturn(TIMESTAMP)
        whenever(transactionSnapshotRepository.save(any()))
            .thenAnswer { invocation -> invocation.getArgument<TransactionSnapshot>(0) }
        whenever(transactionSnapshotRepository.saveAll(any<List<TransactionSnapshot>>()))
            .thenAnswer { invocation -> invocation.getArgument<List<TransactionSnapshot>>(0) }
    }

    @Test
    fun `Given an account with an amount When main account creation transaction Then a credit snapshot is recorded`() {
        // Given
        val requestId = generateRequestId()
        val amount = BigDecimal("10000")
        val account = generateMainAccount()

        // When
        service.postMainAccountCreationTransaction(requestId, account, amount)

        // Then
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.CREDIT &&
                    snapshot.accountId == account.id &&
                    snapshot.amount == BigDecimal("10000.00") &&
                    snapshot.operationType == OperationType.CREATE_MAIN_ACCOUNT &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.requestId == requestId &&
                    snapshot.timestamp == TIMESTAMP
            },
        )
    }

    @Test
    fun `Given an account without an amount When main account creation transaction is posted Then credit snapshot with zero amount is recorded`() {
        // Given
        val requestId = generateRequestId()
        val account = generateMainAccount()

        // When
        service.postMainAccountCreationTransaction(requestId, account, null)

        // Then
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.CREDIT &&
                    snapshot.accountId == account.id &&
                    snapshot.amount == BigDecimal("0.00") &&
                    snapshot.operationType == OperationType.CREATE_MAIN_ACCOUNT &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.requestId == requestId &&
                    snapshot.timestamp == TIMESTAMP
            },
        )
    }

    @Test
    fun `Given a goal account creation request with an initial balance When goal account creation transactions are posted Then credit and debit snapshots are recorded as a pair`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = BigDecimal("10000.00"))
        val goalAccountEntity = generateGoalAccountEntity(request)
        val account = GoalAccount.from(goalAccountEntity)

        // When
        service.postGoalAccountCreationTransactions(request.requestId, account, request.initialBalance)

        // Then
        verify(transactionSnapshotRepository).saveAll(
            argThat { snapshots: List<TransactionSnapshot> ->
                snapshots.size == 2 &&
                    snapshots.single { it.type == TransactionType.CREDIT }.run {
                        accountId == account.id &&
                            amount == BigDecimal("10000.00") &&
                            operationType == OperationType.CREATE_GOAL_ACCOUNT &&
                            status == TransactionStatus.COMPLETED &&
                            requestId == request.requestId
                    } &&
                    snapshots.single { it.type == TransactionType.DEBIT }.run {
                        accountId == account.mainAccountId &&
                            amount == BigDecimal("10000.00") &&
                            operationType == OperationType.CREATE_GOAL_ACCOUNT &&
                            status == TransactionStatus.COMPLETED &&
                            requestId == "${request.requestId}-DEBIT"
                    }
            },
        )
    }

    @Test
    fun `Given a goal account with a balance When the close sweep is posted Then a debit on the goal account and a credit on the main account are recorded as a pair`() {
        // Given
        val expectedRequestId = generateRequestId()
        val goalAccountId = UUID.randomUUID()
        val mainAccountId = UUID.randomUUID()
        val balance = BigDecimal("5000")

        // When
        service.postGoalAccountCloseSweepTransactions(expectedRequestId, goalAccountId, mainAccountId, balance)

        // Then
        verify(transactionSnapshotRepository).saveAll(
            argThat { snapshots: List<TransactionSnapshot> ->
                snapshots.size == 2 &&
                    snapshots.single { it.type == TransactionType.DEBIT }.run {
                        accountId == goalAccountId &&
                            amount == BigDecimal("5000.00") &&
                            operationType == OperationType.CLOSE_GOAL_ACCOUNT &&
                            status == TransactionStatus.COMPLETED &&
                            requestId == expectedRequestId &&
                            timestamp == TIMESTAMP
                    } &&
                    snapshots.single { it.type == TransactionType.CREDIT }.run {
                        accountId == mainAccountId &&
                            amount == BigDecimal("5000.00") &&
                            operationType == OperationType.CLOSE_GOAL_ACCOUNT &&
                            status == TransactionStatus.COMPLETED &&
                            requestId == "$expectedRequestId-DEBIT" &&
                            timestamp == TIMESTAMP
                    }
            },
        )
    }

    @Test
    fun `Given a source and destination account When the transfer is posted Then a debit on the source and a credit on the destination are recorded as a pair`() {
        // Given
        val expectedRequestId = generateRequestId()
        val sourceAccountId = UUID.randomUUID()
        val destinationAccountId = UUID.randomUUID()
        val transferAmount = BigDecimal("1000")

        // When
        service.postTransferTransactions(expectedRequestId, sourceAccountId, destinationAccountId, transferAmount)

        // Then
        verify(transactionSnapshotRepository).saveAll(
            argThat { snapshots: List<TransactionSnapshot> ->
                snapshots.size == 2 &&
                    snapshots.single { it.type == TransactionType.DEBIT }.run {
                        accountId == sourceAccountId &&
                            amount == BigDecimal("1000.00") &&
                            operationType == OperationType.TRANSFER &&
                            status == TransactionStatus.COMPLETED &&
                            requestId == expectedRequestId &&
                            timestamp == TIMESTAMP
                    } &&
                    snapshots.single { it.type == TransactionType.CREDIT }.run {
                        accountId == destinationAccountId &&
                            amount == BigDecimal("1000.00") &&
                            operationType == OperationType.TRANSFER &&
                            status == TransactionStatus.COMPLETED &&
                            requestId == "$expectedRequestId-CREDIT" &&
                            timestamp == TIMESTAMP
                    }
            },
        )
    }

    @Test
    fun `Given a transfer When the transfer is posted Then the source transaction snapshot is returned`() {
        // Given
        val expectedRequestId = generateRequestId()
        val sourceAccountId = UUID.randomUUID()
        val destinationAccountId = UUID.randomUUID()

        // When
        val result = service.postTransferTransactions(expectedRequestId, sourceAccountId, destinationAccountId, BigDecimal("1000"))

        // Then
        assertThat(result.run { accountId to type }).isEqualTo(sourceAccountId to TransactionType.DEBIT)
    }

    @Test
    fun `Given a goal account creation request without an initial balance When goal account creation transactions are posted Then only a credit snapshot with zero amount is recorded`() {
        // Given
        val request = generateGoalAccountCreationRequest(initialBalance = null)
        val goalAccountEntity = generateGoalAccountEntity(request)
        val account = GoalAccount.from(goalAccountEntity)

        // When
        service.postGoalAccountCreationTransactions(request.requestId, account, request.initialBalance)

        // Then
        verify(transactionSnapshotRepository).saveAll(
            argThat { snapshots: List<TransactionSnapshot> ->
                snapshots.size == 1 &&
                    snapshots.single().run {
                        type == TransactionType.CREDIT &&
                            accountId == account.id &&
                            amount == BigDecimal("0.00") &&
                            operationType == OperationType.CREATE_GOAL_ACCOUNT &&
                            status == TransactionStatus.COMPLETED &&
                            requestId == request.requestId &&
                            timestamp == TIMESTAMP
                    }
            },
        )
    }

    @Test
    fun `Given an account and an amount When deposit transaction is posted Then a credit snapshot for the deposit operation is recorded`() {
        // Given
        val requestId = generateRequestId()
        val amount = BigDecimal("1000")
        val account = generateMainAccount()

        // When
        val result = service.postDepositTransaction(requestId, account.id, amount)

        // Then
        assertThat(result.requestId).isEqualTo(requestId)
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.CREDIT &&
                    snapshot.accountId == account.id &&
                    snapshot.amount == BigDecimal("1000.00") &&
                    snapshot.operationType == OperationType.DEPOSIT &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.requestId == requestId &&
                    snapshot.timestamp == TIMESTAMP
            },
        )
    }

    @Test
    fun `Given an account and an amount When withdraw transaction is posted Then a debit snapshot for the withdraw operation is recorded`() {
        // Given
        val requestId = generateRequestId()
        val amount = BigDecimal("1000")
        val account = generateMainAccount()

        // When
        val result = service.postWithdrawTransaction(requestId, account.id, amount)

        // Then
        assertThat(result.requestId).isEqualTo(requestId)
        verify(transactionSnapshotRepository).save(
            argThat { snapshot: TransactionSnapshot ->
                snapshot.type == TransactionType.DEBIT &&
                    snapshot.accountId == account.id &&
                    snapshot.amount == BigDecimal("1000.00") &&
                    snapshot.operationType == OperationType.WITHDRAW &&
                    snapshot.status == TransactionStatus.COMPLETED &&
                    snapshot.requestId == requestId &&
                    snapshot.timestamp == TIMESTAMP
            },
        )
    }

    @Test
    fun `Given a main account creation When the transaction is posted Then exactly one transaction snapshot is saved`() {
        // Given
        val account = generateMainAccount()

        // When
        service.postMainAccountCreationTransaction(generateRequestId(), account, BigDecimal("10000"))

        // Then
        verify(transactionSnapshotRepository).save(any())
        verify(transactionSnapshotRepository, never()).saveAll(any<List<TransactionSnapshot>>())
    }

    @Test
    fun `Given a deposit When the transaction is posted Then exactly one transaction snapshot is saved`() {
        // Given
        val account = generateMainAccount()

        // When
        service.postDepositTransaction(generateRequestId(), account.id, BigDecimal("1000"))

        // Then
        verify(transactionSnapshotRepository).save(any())
        verify(transactionSnapshotRepository, never()).saveAll(any<List<TransactionSnapshot>>())
    }

    @Test
    fun `Given a withdrawal When the transaction is posted Then exactly one transaction snapshot is saved`() {
        // Given
        val account = generateMainAccount()

        // When
        service.postWithdrawTransaction(generateRequestId(), account.id, BigDecimal("1000"))

        // Then
        verify(transactionSnapshotRepository).save(any())
        verify(transactionSnapshotRepository, never()).saveAll(any<List<TransactionSnapshot>>())
    }
}
