package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.entity.*;
import com.eventsourcing.bank_core.repository.LedgerAccountRepository;
import com.eventsourcing.bank_core.repository.LedgerTransactionRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LedgerServiceTest {

    @Mock
    private LedgerAccountRepository ledgerAccountRepository;

    @Mock
    private LedgerTransactionRepository ledgerTransactionRepository;

    @InjectMocks
    private LedgerService ledgerService;

    private LedgerAccount cashAsset;
    private LedgerAccount customerDeposits;

    private Account sender;
    private Account receiver;

    private BigDecimal amount;

    @BeforeEach
    void setUp() {

        amount = new BigDecimal("500.00");

        cashAsset = new LedgerAccount(
                "CASH_ASSET",
                "Cash Asset",
                LedgerAccountType.ASSET
        );

        customerDeposits = new LedgerAccount(
                "CUSTOMER_DEPOSITS",
                "Customer Deposits",
                LedgerAccountType.LIABILITY
        );

        sender = Account.builder()
                .id(UUID.randomUUID())
                .accountNumber("ACC001")
                .status(AccountStatus.ACTIVE)
                .balance(new BigDecimal("5000"))
                .build();

        receiver = Account.builder()
                .id(UUID.randomUUID())
                .accountNumber("ACC002")
                .status(AccountStatus.ACTIVE)
                .balance(new BigDecimal("1000"))
                .build();
    }

    private void mockLedgerAccounts() {

        when(ledgerAccountRepository
                .findByAccountCode("CASH_ASSET"))
                .thenReturn(Optional.of(cashAsset));

        when(ledgerAccountRepository
                .findByAccountCode("CUSTOMER_DEPOSITS"))
                .thenReturn(Optional.of(customerDeposits));
    }

    private void mockTransactionSave() {

        when(ledgerTransactionRepository
                .save(any(LedgerTransaction.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));
    }

    private void assertBalanced(LedgerTransaction transaction) {

        BigDecimal totalDebit = transaction.getEntries()
                .stream()
                .filter(entry ->
                        entry.getEntryType() == LedgerEntryType.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCredit = transaction.getEntries()
                .stream()
                .filter(entry ->
                        entry.getEntryType() == LedgerEntryType.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, totalDebit.compareTo(totalCredit));
        assertEquals(0, amount.compareTo(totalDebit));
    }

    // Test 1: Successful deposit
    @Test
    void shouldRecordDepositSuccessfully() {

        mockLedgerAccounts();
        mockTransactionSave();

        LedgerTransaction transaction =
                ledgerService.recordDeposit(sender, amount);

        assertNotNull(transaction);

        List<LedgerEntry> entries =
                transaction.getEntries();

        assertEquals(2, entries.size());

        LedgerEntry debit = entries.get(0);
        LedgerEntry credit = entries.get(1);

        assertEquals(LedgerEntryType.DEBIT,
                debit.getEntryType());

        assertEquals(cashAsset,
                debit.getLedgerAccount());

        assertNull(debit.getCustomerAccount());

        assertEquals(LedgerEntryType.CREDIT,
                credit.getEntryType());

        assertEquals(customerDeposits,
                credit.getLedgerAccount());

        assertEquals(sender,
                credit.getCustomerAccount());

        assertEquals(amount, debit.getAmount());
        assertEquals(amount, credit.getAmount());

        assertBalanced(transaction);

        verify(ledgerTransactionRepository)
                .save(transaction);
    }

    // Test 2: Successful withdrawal
    @Test
    void shouldRecordWithdrawalSuccessfully() {

        mockLedgerAccounts();
        mockTransactionSave();

        LedgerTransaction transaction =
                ledgerService.recordWithdrawal(sender, amount);

        List<LedgerEntry> entries =
                transaction.getEntries();

        assertEquals(2, entries.size());

        LedgerEntry debit = entries.get(0);
        LedgerEntry credit = entries.get(1);

        assertEquals(LedgerEntryType.DEBIT,
                debit.getEntryType());

        assertEquals(customerDeposits,
                debit.getLedgerAccount());

        assertEquals(sender,
                debit.getCustomerAccount());

        assertEquals(LedgerEntryType.CREDIT,
                credit.getEntryType());

        assertEquals(cashAsset,
                credit.getLedgerAccount());

        assertNull(credit.getCustomerAccount());

        assertEquals(amount, debit.getAmount());
        assertEquals(amount, credit.getAmount());

        assertBalanced(transaction);

        verify(ledgerTransactionRepository)
                .save(transaction);
    }

    // Test 3: Successful transfer
    @Test
    void shouldRecordTransferSuccessfully() {

        when(ledgerAccountRepository
                .findByAccountCode("CUSTOMER_DEPOSITS"))
                .thenReturn(Optional.of(customerDeposits));

        mockTransactionSave();

        LedgerTransaction transaction =
                ledgerService.recordTransfer(
                        sender, receiver, amount);

        List<LedgerEntry> entries =
                transaction.getEntries();

        assertEquals(2, entries.size());

        LedgerEntry debit = entries.get(0);
        LedgerEntry credit = entries.get(1);

        assertEquals(LedgerEntryType.DEBIT,
                debit.getEntryType());

        assertEquals(sender,
                debit.getCustomerAccount());

        assertEquals(LedgerEntryType.CREDIT,
                credit.getEntryType());

        assertEquals(receiver,
                credit.getCustomerAccount());

        assertEquals(customerDeposits,
                debit.getLedgerAccount());

        assertEquals(customerDeposits,
                credit.getLedgerAccount());

        assertEquals(amount, debit.getAmount());
        assertEquals(amount, credit.getAmount());

        assertBalanced(transaction);

        verify(ledgerTransactionRepository)
                .save(transaction);
    }

    // Test 4: General balanced transaction
    @Test
    void shouldRecordBalancedTransaction() {

        mockLedgerAccounts();
        mockTransactionSave();

        LedgerTransaction transaction =
                ledgerService.recordTransaction(
                        "Manual ledger transaction",
                        "CASH_ASSET",
                        "CUSTOMER_DEPOSITS",
                        amount,
                        amount
                );

        assertEquals(2, transaction.getEntries().size());

        assertBalanced(transaction);

        verify(ledgerTransactionRepository)
                .save(transaction);
    }

    // Test 5: Unbalanced transaction
    @Test
    void shouldRejectUnbalancedTransaction() {

        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class,
                        () -> ledgerService.recordTransaction(
                                "Invalid transaction",
                                "CASH_ASSET",
                                "CUSTOMER_DEPOSITS",
                                new BigDecimal("500"),
                                new BigDecimal("400")
                        ));

        assertEquals(
                "Ledger debits and credits must balance",
                exception.getMessage());

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }

    // Test 6: Negative amount
    @Test
    void shouldRejectNegativeAmount() {

        assertThrows(IllegalArgumentException.class,
                () -> ledgerService.recordDeposit(
                        sender, new BigDecimal("-500")));

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }

    // Test 7: Zero amount
    @Test
    void shouldRejectZeroAmount() {

        assertThrows(IllegalArgumentException.class,
                () -> ledgerService.recordWithdrawal(
                        sender, BigDecimal.ZERO));

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }

    // Test 8: Null amount
    @Test
    void shouldRejectNullAmount() {

        assertThrows(IllegalArgumentException.class,
                () -> ledgerService.recordDeposit(
                        sender, null));

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }

    // Test 9: Missing ledger account
    @Test
    void shouldRejectMissingLedgerAccount() {

        when(ledgerAccountRepository
                .findByAccountCode("CASH_ASSET"))
                .thenReturn(Optional.empty());

        IllegalStateException exception =
                assertThrows(IllegalStateException.class,
                        () -> ledgerService.recordDeposit(
                                sender, amount));

        assertEquals(
                "Required ledger account is not configured",
                exception.getMessage());

        verifyNoInteractions(ledgerTransactionRepository);
    }

    // Test 10: Same debit and credit ledger
    @Test
    void shouldRejectSameLedgerAccount() {

        assertThrows(IllegalArgumentException.class,
                () -> ledgerService.recordTransaction(
                        "Invalid transaction",
                        "CASH_ASSET",
                        "CASH_ASSET",
                        amount,
                        amount
                ));

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }

    // Test 11: Invalid description
    @Test
    void shouldRejectBlankDescription() {

        assertThrows(IllegalArgumentException.class,
                () -> ledgerService.recordTransaction(
                        " ",
                        "CASH_ASSET",
                        "CUSTOMER_DEPOSITS",
                        amount,
                        amount
                ));

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }

    // Test 12: Invalid decimal precision
    @Test
    void shouldRejectInvalidDecimalPrecision() {

        assertThrows(IllegalArgumentException.class,
                () -> ledgerService.recordDeposit(
                        sender, new BigDecimal("100.123")));

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }

    // Test 13: Maximum amount limit
    @Test
    void shouldRejectAmountAboveMaximumLimit() {

        assertThrows(IllegalArgumentException.class,
                () -> ledgerService.recordDeposit(
                        sender,
                        new BigDecimal("100000000000000000.00")));

        verifyNoInteractions(
                ledgerAccountRepository,
                ledgerTransactionRepository);
    }
}