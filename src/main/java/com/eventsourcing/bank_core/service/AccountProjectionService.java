package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventPayload;
import com.eventsourcing.bank_core.entity.Account;
import com.eventsourcing.bank_core.entity.AccountReadModel;
import com.eventsourcing.bank_core.repository.AccountReadModelRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AccountProjectionService {

    private final AccountReadModelRepository readModelRepository;

    @Transactional
    public int applyEvent(AccountEventPayload event) {
        return readModelRepository.upsertAccountProjection(
                event.accountId(),
                event.accountNumber(),
                event.accountHolderName(),
                event.accountType(),
                event.balance(),
                event.status(),
                event.createdAt(),
                event.eventVersion()
        );
    }

    @Transactional
    public void synchronizeAccount(Account account) {

        AccountReadModel readModel = readModelRepository
                .findById(account.getId())
                .orElseGet(AccountReadModel::new);

        readModel.setId(account.getId());
        readModel.setAccountNumber(account.getAccountNumber());
        readModel.setAccountHolderName(account.getAccountHolderName());
        readModel.setAccountType(account.getAccountType());
        readModel.setBalance(account.getBalance());
        readModel.setStatus(account.getStatus());
        readModel.setCreatedAt(account.getCreatedAt());
        readModel.setLastUpdatedAt(LocalDateTime.now());

        readModelRepository.save(readModel);
    }
}