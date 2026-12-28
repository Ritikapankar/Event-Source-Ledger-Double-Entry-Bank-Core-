package com.eventsourcing.bank_core.controller;

import com.eventsourcing.bank_core.dto.AccountResponse;
import com.eventsourcing.bank_core.dto.CreateAccountRequest;
import com.eventsourcing.bank_core.dto.MoneyRequest;
import com.eventsourcing.bank_core.dto.AccountReconciliationResponse;

import com.eventsourcing.bank_core.service.AccountCommandService;
import com.eventsourcing.bank_core.service.AccountQueryService;
import com.eventsourcing.bank_core.service.AccountEventService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountCommandService accountCommandService;
    private final AccountQueryService accountQueryService;
    private final AccountEventService accountEventService;

    // ================= COMMAND OPERATIONS =================

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(
            @Valid @RequestBody CreateAccountRequest request) {

        AccountResponse response =
                accountCommandService.createAccount(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{id}/deposit")
    public ResponseEntity<AccountResponse> depositMoney(
            @PathVariable UUID id,
            @Valid @RequestBody MoneyRequest request) {

        AccountResponse response =
                accountCommandService.depositMoney(id, request.getAmount());

        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/withdraw")
    public ResponseEntity<AccountResponse> withdrawMoney(
            @PathVariable UUID id,
            @Valid @RequestBody MoneyRequest request) {

        AccountResponse response =
                accountCommandService.withdrawMoney(id, request.getAmount());

        return ResponseEntity.ok(response);
    }

    // ================= QUERY OPERATIONS =================

    @GetMapping
    public ResponseEntity<List<AccountResponse>> getAllAccounts() {

        return ResponseEntity.ok(
                accountQueryService.getAllAccounts());
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> getAccountById(
            @PathVariable UUID id) {

        return ResponseEntity.ok(
                accountQueryService.getAccountById(id));
    }

    // ================= EVENT SOURCING =================

    @GetMapping("/{id}/replay-balance")
    public ResponseEntity<BigDecimal> replayBalance(
            @PathVariable UUID id) {

        return ResponseEntity.ok(
                accountEventService.replayBalance(id));
    }

    @GetMapping("/{id}/reconciliation")
    public ResponseEntity<AccountReconciliationResponse> reconcileBalance(
            @PathVariable UUID id) {

        return ResponseEntity.ok(
                accountEventService.reconcileBalance(id));
    }
}