package com.eventsourcing.bank_core.repository;

import com.eventsourcing.bank_core.entity.ProcessedEvent;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ProcessedEventRepository
        extends JpaRepository<ProcessedEvent, UUID> {

    boolean existsByAccountIdAndEventVersion(
        UUID accountId,
        Long eventVersion
    );

    @Modifying
    @Query(value = """
        INSERT INTO processed_events
        (id, account_id, event_version, processed_at)
        VALUES (:id, :accountId, :eventVersion, CURRENT_TIMESTAMP)
        ON CONFLICT (account_id, event_version)
        DO NOTHING
        """, nativeQuery = true)
    int insertIfNotExists(
        @Param("id") UUID id,
        @Param("accountId") UUID accountId,
        @Param("eventVersion") Long eventVersion
    );
}