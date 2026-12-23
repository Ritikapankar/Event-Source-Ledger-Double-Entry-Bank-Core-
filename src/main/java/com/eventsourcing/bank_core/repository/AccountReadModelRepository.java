package com.eventsourcing.bank_core.repository;

import com.eventsourcing.bank_core.entity.AccountReadModel;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public interface AccountReadModelRepository
        extends JpaRepository<AccountReadModel, UUID> {

    @Modifying
    @Query(value = """
        INSERT INTO account_read_model (
            id,
            account_number,
            account_holder_name,
            account_type,
            balance,
            status,
            created_at,
            last_updated_at,
            last_event_version
        )
        VALUES (
            :id,
            :accountNumber,
            :accountHolderName,
            :accountType,
            :balance,
            :status,
            :createdAt,
            CURRENT_TIMESTAMP,
            :eventVersion
        )
        ON CONFLICT (id)
        DO UPDATE SET
            account_number = EXCLUDED.account_number,
            account_holder_name = EXCLUDED.account_holder_name,
            account_type = EXCLUDED.account_type,
            balance = EXCLUDED.balance,
            status = EXCLUDED.status,
            last_updated_at = CURRENT_TIMESTAMP,
            last_event_version = EXCLUDED.last_event_version
        WHERE account_read_model.last_event_version
              < EXCLUDED.last_event_version
        """, nativeQuery = true)
    int upsertAccountProjection(
        @Param("id") UUID id,
        @Param("accountNumber") String accountNumber,
        @Param("accountHolderName") String accountHolderName,
        @Param("accountType") String accountType,
        @Param("balance") BigDecimal balance,
        @Param("status") String status,
        @Param("createdAt") LocalDateTime createdAt,
        @Param("eventVersion") Long eventVersion
    );
}