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

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountCommandService {

    private final AccountRepository accountRepository;
    private final AccountEventService accountEventService;
    private final AccountMapper accountMapper;
    private final AccountProjectionService accountProjectionService;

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

        // Synchronize Read Model
        accountProjectionService.synchronizeAccount(savedAccount);

        return accountMapper.toResponse(savedAccount);
    }

    // Deposit Money
    @Transactional
    public AccountResponse depositMoney(UUID accountId, BigDecimal amount) {

        Account account = findActiveAccount(accountId);

        validateAmount(amount);

        account.setBalance(account.getBalance().add(amount));

        Account updatedAccount = accountRepository.save(account);

        accountEventService.recordEvent(
                updatedAccount,
                AccountEventType.MONEY_DEPOSITED,
                amount,
                "Money deposited into account"
        );

        // Synchronize Read Model
        accountProjectionService.synchronizeAccount(updatedAccount);

        return accountMapper.toResponse(updatedAccount);
    }

    // Withdraw Money
    @Transactional
    public AccountResponse withdrawMoney(UUID accountId, BigDecimal amount) {

        Account account = findActiveAccount(accountId);

        validateAmount(amount);

        if (account.getBalance().compareTo(amount) < 0) {
            throw new RuntimeException("Insufficient balance");
        }

        account.setBalance(account.getBalance().subtract(amount));

        Account updatedAccount = accountRepository.save(account);

        accountEventService.recordEvent(
                updatedAccount,
                AccountEventType.MONEY_WITHDRAWN,
                amount,
                "Money withdrawn from account"
        );

        // Synchronize Read Model
        accountProjectionService.synchronizeAccount(updatedAccount);

        return accountMapper.toResponse(updatedAccount);
    }

    // Find Active Account
    private Account findActiveAccount(UUID accountId) {

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() ->
                        new RuntimeException("Account not found: " + accountId));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new RuntimeException("Account is not active");
        }

        return account;
    }

    // Validate Amount
    private void validateAmount(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Amount must be greater than zero");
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