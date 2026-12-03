package com.eventsourcing.bank_core.mapper;

import org.springframework.stereotype.Component;

import com.eventsourcing.bank_core.dto.AccountResponse;
import com.eventsourcing.bank_core.entity.Account;
import com.eventsourcing.bank_core.entity.AccountReadModel;

@Component
public class AccountMapper {

    // Write Model to DTO
    public AccountResponse toResponse(Account account) {

        return AccountResponse.builder()
                .id(account.getId())
                .accountHolderName(account.getAccountHolderName())
                .accountType(account.getAccountType())
                .balance(account.getBalance())
                .accountNumber(account.getAccountNumber())
                .status(account.getStatus())
                .createdAt(account.getCreatedAt())
                .build();
    }

    // Read Model to DTO
    public AccountResponse toResponse(AccountReadModel account) {

        return AccountResponse.builder()
                .id(account.getId())
                .accountHolderName(account.getAccountHolderName())
                .accountType(account.getAccountType())
                .balance(account.getBalance())
                .accountNumber(account.getAccountNumber())
                .status(account.getStatus())
                .createdAt(account.getCreatedAt())
                .build();
    }
}