
package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.entity.*;
import com.eventsourcing.bank_core.repository.LedgerAccountRepository;
import com.eventsourcing.bank_core.repository.LedgerTransactionRepository;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class LedgerService {

    private static final BigDecimal MAX_ENTRY_AMOUNT =
        new BigDecimal("99999999999999999.99");

    private final LedgerAccountRepository ledgerAccountRepository;
    private final LedgerTransactionRepository ledgerTransactionRepository;

    @Transactional
    public LedgerTransaction recordTransaction(
            String description,
            String debitAccountCode,
            String creditAccountCode,
            BigDecimal debitAmount,
            BigDecimal creditAmount) {

        validateDescription(description);
        validateAmount(debitAmount);
        validateAmount(creditAmount);
        if (debitAmount.compareTo(creditAmount) != 0) {
            throw new IllegalArgumentException(
                "Ledger debits and credits must balance"
            );
        }
        if (Objects.equals(debitAccountCode, creditAccountCode)) {
            throw new IllegalArgumentException(
                "Debit and credit ledger accounts must differ"
            );
        }

        LedgerAccount debitAccount = ledgerAccountRepository.findByAccountCode(debitAccountCode)
                .orElseThrow(() -> new RuntimeException("Debit ledger account not found: " + debitAccountCode));
        LedgerAccount creditAccount = ledgerAccountRepository.findByAccountCode(creditAccountCode)
                .orElseThrow(() -> new RuntimeException("Credit ledger account not found: " + creditAccountCode));

        return saveBalancedTransaction(
            description,
            debitAccount,
            null,
            LedgerEntryType.DEBIT,
            debitAmount,
            creditAccount,
            null,
            LedgerEntryType.CREDIT,
            creditAmount
        );
    }

    @Transactional
    public LedgerTransaction recordDeposit(Account account, BigDecimal amount) {
        validateAmount(amount);
        LedgerAccount cashAsset = findLedgerAccount("CASH_ASSET");
        LedgerAccount customerDeposits = findLedgerAccount("CUSTOMER_DEPOSITS");
        return saveBalancedTransaction(
            "Deposit to " + account.getAccountNumber(),
            cashAsset,
            null,
            LedgerEntryType.DEBIT,
            amount,
            customerDeposits,
            account,
            LedgerEntryType.CREDIT,
            amount
        );
    }

    @Transactional
    public LedgerTransaction recordWithdrawal(Account account, BigDecimal amount) {
        validateAmount(amount);
        LedgerAccount cashAsset = findLedgerAccount("CASH_ASSET");
        LedgerAccount customerDeposits = findLedgerAccount("CUSTOMER_DEPOSITS");
        return saveBalancedTransaction(
            "Withdrawal from " + account.getAccountNumber(),
            customerDeposits,
            account,
            LedgerEntryType.DEBIT,
            amount,
            cashAsset,
            null,
            LedgerEntryType.CREDIT,
            amount
        );
    }

    @Transactional
    public LedgerTransaction recordTransfer(
            Account sender,
            Account receiver,
            BigDecimal amount) {

        validateAmount(amount);

        LedgerAccount customerDeposits = findLedgerAccount("CUSTOMER_DEPOSITS");
        return saveBalancedTransaction(
            "Transfer from " + sender.getAccountNumber()
                + " to " + receiver.getAccountNumber(),
            customerDeposits,
            sender,
            LedgerEntryType.DEBIT,
            amount,
            customerDeposits,
            receiver,
            LedgerEntryType.CREDIT,
            amount
        );
    }

    private LedgerAccount findLedgerAccount(String accountCode) {
        return ledgerAccountRepository.findByAccountCode(accountCode)
            .orElseThrow(() -> new IllegalStateException(
                "Required ledger account is not configured"
            ));
    }

    private LedgerTransaction saveBalancedTransaction(
            String description,
            LedgerAccount debitLedger,
            Account debitCustomer,
            LedgerEntryType debitType,
            BigDecimal debitAmount,
            LedgerAccount creditLedger,
            Account creditCustomer,
            LedgerEntryType creditType,
            BigDecimal creditAmount) {
        if (debitAmount.compareTo(creditAmount) != 0) {
            throw new IllegalArgumentException(
                "Ledger debits and credits must balance"
            );
        }

        LedgerTransaction transaction = new LedgerTransaction(description);
        transaction.addEntry(new LedgerEntry(
            debitLedger,
            debitCustomer,
            debitType,
            debitAmount
        ));
        transaction.addEntry(new LedgerEntry(
            creditLedger,
            creditCustomer,
            creditType,
            creditAmount
        ));
        return ledgerTransactionRepository.save(transaction);
    }

    private void validateDescription(String description) {
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description is required");
        }
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0
                || amount.scale() > 2
                || amount.compareTo(MAX_ENTRY_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                "Amount must be positive with at most two decimal places"
            );
        }
    }
}
