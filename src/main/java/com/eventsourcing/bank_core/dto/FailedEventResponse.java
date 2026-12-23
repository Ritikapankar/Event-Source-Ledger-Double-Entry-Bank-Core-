package com.eventsourcing.bank_core.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.entity.FailedEventStatus;

public record FailedEventResponse(
    UUID id,
    UUID accountId,
    Long eventVersion,
    String topic,
    int partitionNumber,
    long kafkaOffset,
    FailedEventStatus status,
    int recoveryAttempts,
    LocalDateTime failedAt,
    LocalDateTime recoveryStartedAt,
    LocalDateTime recoveredAt
) {
    public static FailedEventResponse from(FailedEvent failedEvent) {
        return new FailedEventResponse(
            failedEvent.getId(),
            failedEvent.getAccountId(),
            failedEvent.getEventVersion(),
            failedEvent.getTopic(),
            failedEvent.getPartitionNumber(),
            failedEvent.getKafkaOffset(),
            failedEvent.getStatus(),
            failedEvent.getRecoveryAttempts(),
            failedEvent.getFailedAt(),
            failedEvent.getRecoveryStartedAt(),
            failedEvent.getRecoveredAt()
        );
    }
}
