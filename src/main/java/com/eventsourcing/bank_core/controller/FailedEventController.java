package com.eventsourcing.bank_core.controller;

import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.data.domain.Sort;

import com.eventsourcing.bank_core.dto.FailedEventResponse;
import com.eventsourcing.bank_core.entity.FailedEventStatus;
import com.eventsourcing.bank_core.service.FailedEventRecoveryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/failed-events")
@RequiredArgsConstructor
@Profile("local")
public class FailedEventController {

    private final FailedEventRecoveryService recoveryService;

    @GetMapping
    public ResponseEntity<Page<FailedEventResponse>> listFailedEvents(
            @RequestParam(required = false) FailedEventStatus status,
            @PageableDefault(size = 20, sort = "failedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return ResponseEntity.ok(
            recoveryService.listFailedEvents(status, pageable)
        );
    }

    @PostMapping("/{id}/recover")
    public ResponseEntity<FailedEventResponse> recover(
            @PathVariable UUID id) {
        return ResponseEntity.accepted().body(recoveryService.recover(id));
    }
}
