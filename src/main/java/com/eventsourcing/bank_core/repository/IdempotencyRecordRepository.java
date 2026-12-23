package com.eventsourcing.bank_core.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.eventsourcing.bank_core.entity.IdempotencyRecord;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {
    Optional<IdempotencyRecord> findByIdempotencyKey(String idempotencyKey);

    @Modifying
    @Query(value = """
        INSERT INTO idempotency_records (id, idempotency_key, request_hash, created_at)
        VALUES (:id, :key, :requestHash, CURRENT_TIMESTAMP)
        ON CONFLICT (idempotency_key) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(
        @Param("id") UUID id,
        @Param("key") String idempotencyKey,
        @Param("requestHash") String requestHash
    );
}