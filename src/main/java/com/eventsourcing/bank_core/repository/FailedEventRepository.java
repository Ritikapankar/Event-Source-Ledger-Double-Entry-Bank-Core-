package com.eventsourcing.bank_core.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.entity.FailedEventStatus;

public interface FailedEventRepository
        extends JpaRepository<FailedEvent, UUID> {

    List<FailedEvent> findByStatus(
        FailedEventStatus status
    );

    boolean existsByTopicAndPartitionNumberAndKafkaOffset(
        String topic,
        int partitionNumber,
        long kafkaOffset
    );
}