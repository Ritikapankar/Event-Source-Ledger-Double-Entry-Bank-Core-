package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventType;
import com.eventsourcing.bank_core.dto.TransferRequest;
import com.eventsourcing.bank_core.entity.Account;
import com.eventsourcing.bank_core.entity.AccountStatus;
import com.eventsourcing.bank_core.entity.IdempotencyRecord;
import com.eventsourcing.bank_core.repository.AccountRepository;
import com.eventsourcing.bank_core.repository.IdempotencyRecordRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransferService {

    private static final BigDecimal MAX_TRANSACTION_AMOUNT =
        new BigDecimal("99999999999999999.99");

    private final AccountEventService accountEventService;
    private final AccountRepository accountRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final LedgerService ledgerService;

    @Transactional
    public void transferMoney(TransferRequest request, String idempotencyKey) {

        if (idempotencyKey == null || idempotencyKey.isBlank()
                || idempotencyKey.length() > 255) {
            throw new IllegalArgumentException(
                    "Idempotency key must contain between 1 and 255 characters");
        }

        UUID senderId = request == null ? null : request.getSenderAccountId();
        UUID receiverId = request == null ? null : request.getReceiverAccountId();
        BigDecimal amount = request == null ? null : request.getAmount();
        validateTransfer(senderId, receiverId, amount);

        String requestHash = hashRequest(senderId, receiverId, amount);
        int inserted = idempotencyRecordRepository.insertIfAbsent(
            UUID.randomUUID(),
            idempotencyKey,
            requestHash
        );
        if (inserted == 0) {
            String existingHash = idempotencyRecordRepository
                .findByIdempotencyKey(idempotencyKey)
                .map(IdempotencyRecord::getRequestHash)
                .orElse(null);
            if (!requestHash.equals(existingHash)) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Idempotency key was already used for a different request"
                );
            }
            return;
        }

        Account sender;
        Account receiver;
        if (senderId.compareTo(receiverId) < 0) {
            sender = accountRepository.findByIdForUpdate(senderId)
                .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Sender account not found"
                ));
            receiver = accountRepository.findByIdForUpdate(receiverId)
                .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Receiver account not found"
                ));
        } else {
            receiver = accountRepository.findByIdForUpdate(receiverId)
                .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Receiver account not found"
                ));
            sender = accountRepository.findByIdForUpdate(senderId)
                .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Sender account not found"
                ));
        }

        if (sender.getStatus() != AccountStatus.ACTIVE ||
                receiver.getStatus() != AccountStatus.ACTIVE) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Both accounts must be active"
            );
        }

        if (sender.getBalance().compareTo(amount) < 0) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Insufficient balance"
            );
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

    }

    private void validateTransfer(
            UUID senderId,
            UUID receiverId,
            BigDecimal amount) {
        if (senderId == null || receiverId == null) {
            throw new IllegalArgumentException("Both account IDs are required");
        }
        if (senderId.equals(receiverId)) {
            throw new IllegalArgumentException(
                "Sender and receiver cannot be the same account"
            );
        }
        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0
                || amount.scale() > 2
                || amount.compareTo(MAX_TRANSACTION_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                "Amount must be positive with at most two decimal places"
            );
        }
    }

    private String hashRequest(
            UUID senderId,
            UUID receiverId,
            BigDecimal amount) {
        String canonical = senderId + "|" + receiverId + "|"
            + amount.setScale(2).toPlainString();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}