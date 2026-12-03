package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventType;
import com.eventsourcing.bank_core.dto.TransferRequest;
import com.eventsourcing.bank_core.entity.Account;
import com.eventsourcing.bank_core.entity.AccountStatus;
import com.eventsourcing.bank_core.entity.IdempotencyRecord;
import com.eventsourcing.bank_core.repository.AccountRepository;
import com.eventsourcing.bank_core.repository.IdempotencyRecordRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransferService {

    private final AccountEventService accountEventService;
    private final AccountRepository accountRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final LedgerService ledgerService;
    private final AccountProjectionService accountProjectionService;

    @Transactional
    public void transferMoney(TransferRequest request, String idempotencyKey) {

        // 1. Validate idempotency key
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException(
                    "Idempotency key is required");
        }

        // 2. Check duplicate request
        if (idempotencyRecordRepository
                .findByIdempotencyKey(idempotencyKey).isPresent()) {
            return;
        }

        UUID senderId = request.getSenderAccountId();
        UUID receiverId = request.getReceiverAccountId();
        BigDecimal amount = request.getAmount();

        // 3. Validate accounts
        if (senderId.equals(receiverId)) {
            throw new IllegalArgumentException(
                    "Sender and receiver cannot be same");
        }

        Account sender = accountRepository.findById(senderId)
                .orElseThrow(() ->
                        new RuntimeException("Sender account not found"));

        Account receiver = accountRepository.findById(receiverId)
                .orElseThrow(() ->
                        new RuntimeException("Receiver account not found"));

        if (sender.getStatus() != AccountStatus.ACTIVE ||
                receiver.getStatus() != AccountStatus.ACTIVE) {
            throw new RuntimeException("Both accounts must be active");
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Invalid transfer amount");
        }

        if (sender.getBalance().compareTo(amount) < 0) {
            throw new RuntimeException("Insufficient balance");
        }

        // 4. Update account balances
        sender.setBalance(sender.getBalance().subtract(amount));
        receiver.setBalance(receiver.getBalance().add(amount));

        accountRepository.save(sender);
        accountRepository.save(receiver);

        // 5. Record double-entry ledger
        ledgerService.recordTransfer(sender, receiver, amount);

        // 6. Record account events
        accountEventService.recordEvent(
                sender,
                AccountEventType.MONEY_WITHDRAWN,
                amount,
                "Transfer sent to " + receiver.getAccountNumber()
        );

        accountEventService.recordEvent(
                receiver,
                AccountEventType.MONEY_DEPOSITED,
                amount,
                "Transfer received from " + sender.getAccountNumber()
        );

        // 7. Synchronize CQRS read models
        accountProjectionService.synchronizeAccount(sender);
        accountProjectionService.synchronizeAccount(receiver);

        // 8. Save idempotency key
        idempotencyRecordRepository.save(
                new IdempotencyRecord(idempotencyKey)
        );
    }
}