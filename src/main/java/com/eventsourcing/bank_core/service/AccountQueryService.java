package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountResponse;
import com.eventsourcing.bank_core.entity.AccountReadModel;
import com.eventsourcing.bank_core.mapper.AccountMapper;
import com.eventsourcing.bank_core.repository.AccountReadModelRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountQueryService {

    private final AccountReadModelRepository readModelRepository;
    private final AccountMapper accountMapper;

    // Get All Accounts
    public List<AccountResponse> getAllAccounts() {

        return readModelRepository.findAll()
                .stream()
                .map(accountMapper::toResponse)
                .toList();
    }

    // Get Account By ID
    public AccountResponse getAccountById(UUID id) {

        AccountReadModel account = readModelRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Account not found: " + id));

        return accountMapper.toResponse(account);
    }
}