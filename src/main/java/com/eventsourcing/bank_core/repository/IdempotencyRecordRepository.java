package com.eventsourcing.bank_core.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.eventsourcing.bank_core.entity.IdempotencyRecord;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {
    // Additional methods specific to the inner repository can be defined here
 Optional<IdempotencyRecord> findByIdempotencyKey(String idempotencyKey);
    
}