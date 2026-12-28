package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountResponse;
import com.eventsourcing.bank_core.dto.CreateAccountRequest;
import com.eventsourcing.bank_core.dto.AccountEventType;
import com.eventsourcing.bank_core.entity.Account;
import com.eventsourcing.bank_core.entity.AccountStatus;
import com.eventsourcing.bank_core.repository.AccountRepository;
import com.eventsourcing.bank_core.mapper.AccountMapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountCommandService {

    private static final BigDecimal MAX_TRANSACTION_AMOUNT =
        new BigDecimal("99999999999999999.99");

    private final AccountRepository accountRepository;
    private final AccountEventService accountEventService;
    private final AccountMapper accountMapper;
    private final LedgerService ledgerService;

    // Create Account
    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {

        Account account = Account.builder()
                .accountNumber(generateAccountNumber())
                .accountHolderName(request.getAccountHolderName())
                .accountType(request.getAccountType())
                .balance(BigDecimal.ZERO)
                .status(AccountStatus.ACTIVE)
                .build();

        Account savedAccount = accountRepository.save(account);

        accountEventService.recordEvent(
                savedAccount,
                AccountEventType.ACCOUNT_CREATED,
                BigDecimal.ZERO,
                "Account created"
        );

        return accountMapper.toResponse(savedAccount);
    }

    // Deposit Money
    @Transactional
    public AccountResponse depositMoney(UUID accountId, BigDecimal amount) {

        Account account = findActiveAccountForUpdate(accountId);

        validateAmount(amount);

        ledgerService.recordDeposit(account, amount);
        account.setBalance(account.getBalance().add(amount));

        Account updatedAccount = accountRepository.save(account);

        accountEventService.recordEvent(
                updatedAccount,
                AccountEventType.MONEY_DEPOSITED,
                amount,
                "Money deposited into account"
        );

        return accountMapper.toResponse(updatedAccount);
    }

    // Withdraw Money
    @Transactional
    public AccountResponse withdrawMoney(UUID accountId, BigDecimal amount) {

        Account account = findActiveAccountForUpdate(accountId);

        validateAmount(amount);

        if (account.getBalance().compareTo(amount) < 0) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Insufficient balance"
            );
        }

        ledgerService.recordWithdrawal(account, amount);
        account.setBalance(account.getBalance().subtract(amount));

        Account updatedAccount = accountRepository.save(account);

        accountEventService.recordEvent(
                updatedAccount,
                AccountEventType.MONEY_WITHDRAWN,
                amount,
                "Money withdrawn from account"
        );

        return accountMapper.toResponse(updatedAccount);
    }

    private Account findActiveAccountForUpdate(UUID accountId) {
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Account not found"
                ));
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Account is not active"
            );
        }
        return account;
    }

    // Validate Amount
    private void validateAmount(BigDecimal amount) {

        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0
                || amount.scale() > 2
                || amount.compareTo(MAX_TRANSACTION_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                    "Amount must be positive with at most two decimal places");
        }
    }

    // Generate Account Number
    private String generateAccountNumber() {

        String accountNumber;

        do {
            accountNumber = "ACC" + UUID.randomUUID()
                    .toString()
                    .replace("-", "")
                    .substring(0, 12)
                    .toUpperCase();

        } while (accountRepository.existsByAccountNumber(accountNumber));

        return accountNumber;
    }
}