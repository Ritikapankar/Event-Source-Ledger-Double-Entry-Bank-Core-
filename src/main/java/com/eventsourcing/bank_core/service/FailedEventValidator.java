package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventPayload;
import com.eventsourcing.bank_core.dto.AccountEventType;
import com.eventsourcing.bank_core.entity.AccountStatus;
import com.eventsourcing.bank_core.entity.AccountType;
import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.repository.OutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class FailedEventValidator {

    private static final BigDecimal MAX_TRANSACTION_AMOUNT =
        new BigDecimal("99999999999999999.99");
    private static final BigDecimal MAX_ACCOUNT_BALANCE =
        new BigDecimal("99999999999999999999.9999999999");

    private final ObjectMapper objectMapper;
    private final OutboxRepository outboxRepository;

    public AccountEventPayload validate(FailedEvent failedEvent) {

        if (failedEvent.getPayload() == null) {
            throw new IllegalArgumentException(
                "Event payload is missing"
            );
        }

        AccountEventPayload event;

        try {
            event = objectMapper.readValue(
                failedEvent.getPayload(),
                AccountEventPayload.class
            );
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(
                "Invalid event payload", e
            );
        }

        if (event == null
                || event.accountId() == null
                || event.eventVersion() == null
                || event.eventVersion() <= 0
                || event.accountNumber() == null
                || event.accountNumber().isBlank()
                || event.accountHolderName() == null
                || event.accountHolderName().isBlank()
                || event.accountType() == null
                || event.eventType() == null
                || event.amount() == null
                || event.balance() == null
                || event.status() == null
                || event.createdAt() == null) {

            throw new IllegalArgumentException(
                "Invalid event metadata"
            );
        }

        if (!event.accountId().equals(failedEvent.getAccountId())
                || !event.eventVersion().equals(
                    failedEvent.getEventVersion())) {

            throw new IllegalArgumentException(
                "Event metadata mismatch"
            );
        }

        if (!event.accountId().toString()
                .equals(failedEvent.getEventKey())) {

            throw new IllegalArgumentException(
                "Kafka event key mismatch"
            );
        }

        try {
            AccountType.valueOf(event.accountType());
            AccountStatus.valueOf(event.status());
            AccountEventType.valueOf(event.eventType());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                "Unsupported event value",
                e
            );
        }

        if (event.amount().signum() < 0
                || event.amount().scale() > 2
                || event.amount().compareTo(MAX_TRANSACTION_AMOUNT) > 0
                || event.balance().signum() < 0
                || event.balance().compareTo(MAX_ACCOUNT_BALANCE) > 0) {
            throw new IllegalArgumentException("Invalid event amount");
        }
        if (event.eventType().equals(AccountEventType.ACCOUNT_CREATED.name())
                ? event.amount().compareTo(BigDecimal.ZERO) != 0
                : event.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Invalid event amount");
        }

        boolean originalEventExists =
            outboxRepository.existsByAggregateIdAndPayload(
                event.accountId(),
                failedEvent.getPayload()
            );

        if (!originalEventExists) {
            throw new IllegalArgumentException(
                "Original outbox event not found"
            );
        }

        return event;
    }
}