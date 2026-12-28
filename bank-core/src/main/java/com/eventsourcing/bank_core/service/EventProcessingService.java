package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventPayload;
import com.eventsourcing.bank_core.dto.AccountEventType;
import com.eventsourcing.bank_core.entity.AccountStatus;
import com.eventsourcing.bank_core.entity.AccountType;
import com.eventsourcing.bank_core.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventProcessingService {

    private static final BigDecimal MAX_TRANSACTION_AMOUNT =
        new BigDecimal("99999999999999999.99");
    private static final BigDecimal MAX_ACCOUNT_BALANCE =
        new BigDecimal("99999999999999999999.9999999999");

    private final ProcessedEventRepository processedEventRepository;
    private final AccountProjectionService accountProjectionService;

    @Transactional
    public void processEvent(AccountEventPayload event) {
        validateEvent(event);

        int inserted = processedEventRepository.insertIfNotExists(
            UUID.randomUUID(),
            event.accountId(),
            event.eventVersion()
        );

        if (inserted == 0) {
            log.info(
                "Duplicate event skipped: version={}",
                event.eventVersion()
            );
            return;
        }

        int updated = accountProjectionService.applyEvent(event);

        if (updated == 0) {
            log.info(
                "Outdated event skipped: accountId={}, version={}",
                event.accountId(),
                event.eventVersion()
            );
            return;
        }
       
        log.info(
            "Read model updated: version={}",
            event.eventVersion()
        );
    }

    private void validateEvent(AccountEventPayload event) {
        if (event == null
                || event.accountId() == null
                || event.eventVersion() == null
                || event.eventVersion() <= 0
                || event.accountNumber() == null
                || event.accountHolderName() == null
                || event.accountHolderName().isBlank()
                || event.accountType() == null
                || event.eventType() == null
                || event.amount() == null
                || event.balance() == null
                || event.status() == null
                || event.createdAt() == null) {
            throw new IllegalArgumentException("Invalid account event payload");
        }

        try {
            AccountType.valueOf(event.accountType());
            AccountStatus.valueOf(event.status());
            AccountEventType.valueOf(event.eventType());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                "Unsupported account event value",
                exception
            );
        }

        if (event.amount().signum() < 0
                || event.amount().scale() > 2
                || event.balance().signum() < 0
                || event.amount().compareTo(MAX_TRANSACTION_AMOUNT) > 0
                || event.balance().compareTo(MAX_ACCOUNT_BALANCE) > 0) {
            throw new IllegalArgumentException("Invalid account event amount");
        }

        if (event.eventType().equals(AccountEventType.ACCOUNT_CREATED.name())
                && event.amount().compareTo(BigDecimal.ZERO) != 0) {
            throw new IllegalArgumentException(
                "Account creation event amount must be zero"
            );
        }
        if (!event.eventType().equals(AccountEventType.ACCOUNT_CREATED.name())
                && event.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                "Money event amount must be positive"
            );
        }
    }
}