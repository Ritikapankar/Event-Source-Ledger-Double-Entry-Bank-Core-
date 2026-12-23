package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventType;
import com.eventsourcing.bank_core.entity.Account;
import com.eventsourcing.bank_core.entity.AccountStatus;
import com.eventsourcing.bank_core.repository.AccountRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private AccountEventService accountEventService;

    @Mock
    private LedgerService ledgerService;

    @InjectMocks
    private AccountService accountService;

    private UUID accountId;
    private Account account;

    @BeforeEach
    void setUp() {

        accountId = UUID.randomUUID();

        account = Account.builder()
                .id(accountId)
                .status(AccountStatus.ACTIVE)
                .balance(new BigDecimal("1000"))
                .build();
    }

    // Test 1: Successful deposit
    @Test
    void shouldDepositMoneySuccessfully() {

        BigDecimal amount = new BigDecimal("500");

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(accountRepository.save(account))
                .thenReturn(account);

        accountService.depositMoney(accountId, amount);

        assertEquals(new BigDecimal("1500"),
                account.getBalance());

        verify(ledgerService).recordDeposit(account, amount);

        verify(accountRepository).save(account);

        verify(accountEventService).recordEvent(
                account,
                AccountEventType.MONEY_DEPOSITED,
                amount,
                "Money deposited into account"
        );
    }

    // Test 2: Null deposit amount
    @Test
    void shouldRejectNullDepositAmount() {

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalArgumentException.class,
                () -> accountService.depositMoney(accountId, null));

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }

    // Test 3: Negative deposit amount
    @Test
    void shouldRejectNegativeDepositAmount() {

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalArgumentException.class,
                () -> accountService.depositMoney(
                        accountId, new BigDecimal("-500")));

        assertEquals(new BigDecimal("1000"),
                account.getBalance());

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }

    // Test 4: Zero deposit amount
    @Test
    void shouldRejectZeroDepositAmount() {

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalArgumentException.class,
                () -> accountService.depositMoney(
                        accountId, BigDecimal.ZERO));

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }

    // Test 5: Null existing balance
    @Test
    void shouldHandleNullExistingBalance() {

        account.setBalance(null);

        BigDecimal amount = new BigDecimal("25.50");

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(accountRepository.save(account))
                .thenReturn(account);

        accountService.depositMoney(accountId, amount);

        assertEquals(new BigDecimal("25.50"),
                account.getBalance());

        verify(ledgerService).recordDeposit(account, amount);

        verify(accountRepository).save(account);
    }

    // Test 6: Account not found
    @Test
    void shouldRejectDepositWhenAccountNotFound() {

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> accountService.depositMoney(
                                accountId, new BigDecimal("500")));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        assertEquals("Account not found",
                exception.getReason());

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }

    // Test 7: Closed account
    @Test
    void shouldRejectDepositIntoClosedAccount() {

        account.setStatus(AccountStatus.CLOSED);

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> accountService.depositMoney(
                                accountId, new BigDecimal("500")));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals("Account is not active",
                exception.getReason());

        assertEquals(new BigDecimal("1000"),
                account.getBalance());

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }

    // Test 8: Successful withdrawal
    @Test
    void shouldWithdrawMoneySuccessfully() {

        BigDecimal amount = new BigDecimal("300");

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(accountRepository.save(account))
                .thenReturn(account);

        accountService.withdrawMoney(accountId, amount);

        assertEquals(new BigDecimal("700"),
                account.getBalance());

        verify(ledgerService).recordWithdrawal(account, amount);

        verify(accountRepository).save(account);

        verify(accountEventService).recordEvent(
                account,
                AccountEventType.MONEY_WITHDRAWN,
                amount,
                "Money withdrawn from account"
        );
    }

    // Test 9: Insufficient balance
    @Test
    void shouldRejectWithdrawalWhenBalanceIsInsufficient() {

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> accountService.withdrawMoney(
                                accountId, new BigDecimal("1500")));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals("Insufficient balance",
                exception.getReason());

        assertEquals(new BigDecimal("1000"),
                account.getBalance());

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }

    // Test 10: Invalid decimal precision
    @Test
    void shouldRejectAmountWithMoreThanTwoDecimalPlaces() {

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalArgumentException.class,
                () -> accountService.depositMoney(
                        accountId, new BigDecimal("100.123")));

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }

    // Test 11: Maximum transaction amount
    @Test
    void shouldRejectAmountExceedingMaximumLimit() {

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalArgumentException.class,
                () -> accountService.depositMoney(
                        accountId,
                        new BigDecimal("100000000000000000.00")));

        verify(accountRepository, never())
                .save(any(Account.class));

        verifyNoInteractions(ledgerService, accountEventService);
    }
}