
package com.eventsourcing.bank_core.repository;

import com.eventsourcing.bank_core.entity.LedgerTransaction;
import java.math.BigDecimal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface LedgerTransactionRepository
        extends JpaRepository<LedgerTransaction, UUID> {

    @Query("""
        SELECT COALESCE(SUM(
            CASE WHEN entry.entryType = com.eventsourcing.bank_core.entity.LedgerEntryType.CREDIT
                 THEN entry.amount ELSE -entry.amount END
        ), 0)
        FROM LedgerEntry entry
        WHERE entry.customerAccount.id = :accountId
          AND entry.ledgerAccount.accountCode = 'CUSTOMER_DEPOSITS'
        """)
    BigDecimal getCustomerDepositBalance(@Param("accountId") UUID accountId);
}
