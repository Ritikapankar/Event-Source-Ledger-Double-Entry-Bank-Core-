package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.AccountEventPayload;
import com.eventsourcing.bank_core.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventProcessingService {

    private final ProcessedEventRepository processedEventRepository;
    private final AccountProjectionService accountProjectionService;

    @Transactional
    public void processEvent(AccountEventPayload event) {

        int inserted = processedEventRepository.insertIfNotExists(
            UUID.randomUUID(),
            event.accountId(),
            event.eventVersion()
        );

        if (inserted == 0) {
            log.info(
                "Duplicate event skipped: accountId={}, version={}",
                event.accountId(),
                event.eventVersion()
            );
            return;
        }

        int updated = accountProjectionService.applyEvent(event);

        if (updated == 0) {
            log.info(
                "Outdated event skipped: accountId={}, version={}",
                event.accountId(),
                event.eventVersion()
            );
            return;
        }
       
        log.info(
            "Read model updated: accountId={}, version={}",
            event.accountId(),
            event.eventVersion()
        );
    }
}