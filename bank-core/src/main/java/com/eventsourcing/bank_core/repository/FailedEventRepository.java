package com.eventsourcing.bank_core.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDateTime;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM FailedEvent f WHERE f.id = :id")
    Optional<FailedEvent> findByIdForUpdate(
        @Param("id") UUID id
    );

    List<FailedEvent> findByAccountIdAndEventVersion(
        UUID accountId,
        Long eventVersion
    );

    Page<FailedEvent> findAllByOrderByFailedAtDesc(Pageable pageable);

    Page<FailedEvent> findByStatusOrderByFailedAtDesc(
        FailedEventStatus status,
        Pageable pageable
    );

    List<FailedEvent> findByStatusAndRecoveryStartedAtBefore(
        FailedEventStatus status,
        LocalDateTime cutoff,
        Pageable pageable
    );

    @Modifying
    @Query(value = """
        INSERT INTO failed_events (
            id, account_id, event_version, event_key, topic,
            partition_number, kafka_offset, payload, error_message,
            status, recovery_attempts, failed_at, version
        )
        VALUES (
            :id, :accountId, :eventVersion, :eventKey, :topic,
            :partitionNumber, :kafkaOffset, :payload, :errorMessage,
            'FAILED', 0, CURRENT_TIMESTAMP, 0
        )
        ON CONFLICT (topic, partition_number, kafka_offset) DO NOTHING
        """, nativeQuery = true)
    int importDltRecordIfAbsent(
        @Param("id") UUID id,
        @Param("accountId") UUID accountId,
        @Param("eventVersion") Long eventVersion,
        @Param("eventKey") String eventKey,
        @Param("topic") String topic,
        @Param("partitionNumber") int partitionNumber,
        @Param("kafkaOffset") long kafkaOffset,
        @Param("payload") String payload,
        @Param("errorMessage") String errorMessage
    );
}