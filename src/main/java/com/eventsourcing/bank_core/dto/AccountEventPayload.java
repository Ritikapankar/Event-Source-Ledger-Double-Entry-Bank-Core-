package com.eventsourcing.bank_core.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record AccountEventPayload(

        UUID accountId,
        String accountNumber,
        String accountHolderName,
        String accountType,
        String eventType,
        BigDecimal amount,
        BigDecimal balance,
        String status,
        Long eventVersion,
        LocalDateTime createdAt

) {}