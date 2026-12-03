package com.eventsourcing.bank_core.repository;

import com.eventsourcing.bank_core.entity.AccountReadModel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AccountReadModelRepository
        extends JpaRepository<AccountReadModel, UUID> {

}