package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventType;
import com.eventsourcing.bank_core.dto.TransferRequest;
import com.eventsourcing.bank_core.entity.Account;
import com.eventsourcing.bank_core.entity.AccountStatus;
import com.eventsourcing.bank_core.entity.IdempotencyRecord;
import com.eventsourcing.bank_core.repository.AccountRepository;
import com.eventsourcing.bank_core.repository.IdempotencyRecordRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private AccountEventService accountEventService;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Mock
    private LedgerService ledgerService;

    @InjectMocks
    private TransferService transferService;

    private UUID senderId;
    private UUID receiverId;

    private Account sender;
    private Account receiver;

    private TransferRequest request;

    private static final String KEY = "transfer-test-001";

    @BeforeEach
    void setUp() {

        senderId = UUID.fromString(
                "00000000-0000-0000-0000-000000000001");

        receiverId = UUID.fromString(
                "00000000-0000-0000-0000-000000000002");

        sender = Account.builder()
                .id(senderId)
                .accountNumber("ACC001")
                .status(AccountStatus.ACTIVE)
                .balance(new BigDecimal("5000"))
                .build();

        receiver = Account.builder()
                .id(receiverId)
                .accountNumber("ACC002")
                .status(AccountStatus.ACTIVE)
                .balance(new BigDecimal("1000"))
                .build();

        request = new TransferRequest();

        request.setSenderAccountId(senderId);
        request.setReceiverAccountId(receiverId);
        request.setAmount(new BigDecimal("2000"));
    }

    private void mockNewRequest() {

        when(idempotencyRecordRepository.insertIfAbsent(
                any(UUID.class), eq(KEY), anyString()))
                .thenReturn(1);
    }

    private void mockAccounts() {

        when(accountRepository.findByIdForUpdate(senderId))
                .thenReturn(Optional.of(sender));

        when(accountRepository.findByIdForUpdate(receiverId))
                .thenReturn(Optional.of(receiver));
    }

    private void verifyNoFinancialWrites() {

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(
                ledgerService, accountEventService);
    }

    // Test 1: Successful transfer
    @Test
    void shouldTransferMoneySuccessfully() {

        mockNewRequest();
        mockAccounts();

        transferService.transferMoney(request, KEY);

        assertEquals(new BigDecimal("3000"),
                sender.getBalance());

        assertEquals(new BigDecimal("3000"),
                receiver.getBalance());

        assertEquals(new BigDecimal("6000"),
                sender.getBalance().add(receiver.getBalance()));

        verify(accountRepository).save(sender);
        verify(accountRepository).save(receiver);

        verify(ledgerService).recordTransfer(
                sender, receiver, request.getAmount());

        verify(accountEventService).recordEvent(
                sender,
                AccountEventType.MONEY_WITHDRAWN,
                request.getAmount(),
                "Transfer sent to ACC002"
        );

        verify(accountEventService).recordEvent(
                receiver,
                AccountEventType.MONEY_DEPOSITED,
                request.getAmount(),
                "Transfer received from ACC001"
        );
    }

    // Test 2: Insufficient balance
    @Test
    void shouldRejectInsufficientBalance() {

        request.setAmount(new BigDecimal("6000"));

        mockNewRequest();
        mockAccounts();

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> transferService.transferMoney(
                                request, KEY));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals("Insufficient balance",
                exception.getReason());

        assertEquals(new BigDecimal("5000"),
                sender.getBalance());

        assertEquals(new BigDecimal("1000"),
                receiver.getBalance());

        verifyNoFinancialWrites();
    }

    // Test 3: Same sender and receiver
    @Test
    void shouldRejectSameAccountTransfer() {

        request.setReceiverAccountId(senderId);

        assertThrows(IllegalArgumentException.class,
                () -> transferService.transferMoney(
                        request, KEY));

        verifyNoInteractions(
                accountRepository,
                idempotencyRecordRepository,
                ledgerService,
                accountEventService);
    }

    // Test 4: Negative amount
    @Test
    void shouldRejectNegativeAmount() {

        request.setAmount(new BigDecimal("-500"));

        assertThrows(IllegalArgumentException.class,
                () -> transferService.transferMoney(
                        request, KEY));

        verifyNoInteractions(
                accountRepository,
                idempotencyRecordRepository,
                ledgerService,
                accountEventService);
    }

    // Test 5: Zero amount
    @Test
    void shouldRejectZeroAmount() {

        request.setAmount(BigDecimal.ZERO);

        assertThrows(IllegalArgumentException.class,
                () -> transferService.transferMoney(
                        request, KEY));

        verifyNoInteractions(
                accountRepository,
                idempotencyRecordRepository,
                ledgerService,
                accountEventService);
    }

    // Test 6: Sender not found
    @Test
    void shouldRejectMissingSender() {

        mockNewRequest();

        when(accountRepository.findByIdForUpdate(senderId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> transferService.transferMoney(
                                request, KEY));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        assertEquals("Sender account not found",
                exception.getReason());

        verifyNoFinancialWrites();
    }

    // Test 7: Receiver not found
    @Test
    void shouldRejectMissingReceiver() {

        mockNewRequest();

        when(accountRepository.findByIdForUpdate(senderId))
                .thenReturn(Optional.of(sender));

        when(accountRepository.findByIdForUpdate(receiverId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> transferService.transferMoney(
                                request, KEY));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        assertEquals("Receiver account not found",
                exception.getReason());

        verifyNoFinancialWrites();
    }

    // Test 8: Inactive account
    @Test
    void shouldRejectInactiveAccount() {

        receiver.setStatus(AccountStatus.CLOSED);

        mockNewRequest();
        mockAccounts();

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> transferService.transferMoney(
                                request, KEY));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals("Both accounts must be active",
                exception.getReason());

        verifyNoFinancialWrites();
    }

    // Test 9: Invalid idempotency key
    @Test
    void shouldRejectBlankIdempotencyKey() {

        assertThrows(IllegalArgumentException.class,
                () -> transferService.transferMoney(
                        request, " "));

        verifyNoInteractions(
                accountRepository,
                idempotencyRecordRepository,
                ledgerService,
                accountEventService);
    }

    // Test 10: Duplicate request
    @Test
    void shouldNotProcessDuplicateTransfer() {

        AtomicReference<String> storedHash =
                new AtomicReference<>();

        when(idempotencyRecordRepository.insertIfAbsent(
                any(UUID.class), eq(KEY), anyString()))
                .thenAnswer(invocation -> {

                    storedHash.set(invocation.getArgument(2));

                    return 0;
                });

        IdempotencyRecord existingRecord =
                mock(IdempotencyRecord.class);

        when(existingRecord.getRequestHash())
                .thenAnswer(invocation -> storedHash.get());

        when(idempotencyRecordRepository.findByIdempotencyKey(KEY))
                .thenReturn(Optional.of(existingRecord));

        transferService.transferMoney(request, KEY);

        verifyNoInteractions(
                accountRepository,
                ledgerService,
                accountEventService);

        assertEquals(new BigDecimal("5000"),
                sender.getBalance());

        assertEquals(new BigDecimal("1000"),
                receiver.getBalance());
    }

    // Test 11: Same key with different request
    @Test
    void shouldRejectSameKeyWithDifferentPayload() {

        when(idempotencyRecordRepository.insertIfAbsent(
                any(UUID.class), eq(KEY), anyString()))
                .thenReturn(0);

        IdempotencyRecord existingRecord =
                mock(IdempotencyRecord.class);

        when(existingRecord.getRequestHash())
                .thenReturn("different-request-hash");

        when(idempotencyRecordRepository.findByIdempotencyKey(KEY))
                .thenReturn(Optional.of(existingRecord));

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> transferService.transferMoney(
                                request, KEY));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals(
                "Idempotency key was already used for a different request",
                exception.getReason());

        verifyNoInteractions(
                accountRepository,
                ledgerService,
                accountEventService);
    }

    // Test 12: Consistent locking order
    @Test
    void shouldLockAccountsInConsistentOrder() {

        request.setSenderAccountId(receiverId);
        request.setReceiverAccountId(senderId);
        request.setAmount(new BigDecimal("500"));

        mockNewRequest();
        mockAccounts();

        transferService.transferMoney(request, KEY);

        InOrder order = inOrder(accountRepository);

        order.verify(accountRepository)
                .findByIdForUpdate(senderId);

        order.verify(accountRepository)
                .findByIdForUpdate(receiverId);

        assertEquals(new BigDecimal("5500"),
                sender.getBalance());

        assertEquals(new BigDecimal("500"),
                receiver.getBalance());
    }

    // Test 13: Invalid decimal precision
    @Test
    void shouldRejectInvalidDecimalPrecision() {

        request.setAmount(new BigDecimal("100.123"));

        assertThrows(IllegalArgumentException.class,
                () -> transferService.transferMoney(
                        request, KEY));

        verifyNoInteractions(
                accountRepository,
                idempotencyRecordRepository,
                ledgerService,
                accountEventService);
    }

    // Test 14: Maximum transaction limit
    @Test
    void shouldRejectAmountAboveMaximumLimit() {

        request.setAmount(
                new BigDecimal("100000000000000000.00"));

        assertThrows(IllegalArgumentException.class,
                () -> transferService.transferMoney(
                        request, KEY));

        verifyNoInteractions(
                accountRepository,
                idempotencyRecordRepository,
                ledgerService,
                accountEventService);
    }
}