package com.eventsourcing.bank_core.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.eventsourcing.bank_core.entity.OutboxEvent;
import com.eventsourcing.bank_core.entity.OutboxStatus;

public interface OutboxRepository
        extends JpaRepository<OutboxEvent, UUID> {

    List<OutboxEvent>
    findTop100ByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
        OutboxStatus status,
        LocalDateTime currentTime
    );

    boolean existsByAggregateIdAndPayload(
        UUID aggregateId,
        String payload
    );
}