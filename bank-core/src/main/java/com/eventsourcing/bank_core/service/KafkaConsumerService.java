package com.eventsourcing.bank_core.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.eventsourcing.bank_core.dto.AccountEventPayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaConsumerService {

    private final ObjectMapper objectMapper;
    private final EventProcessingService eventProcessingService;
    private final FailedEventRecoveryTransactionService recoveryTransactions;

    @KafkaListener(
        topics = "account-events",
        groupId = "${spring.kafka.consumer.group-id}"
    )
    public void consumeEvent(
            ConsumerRecord<String, String> record)
            throws JsonProcessingException {

        log.info(
                "Received event: partition={}, offset={}",
                record.partition(),
                record.offset()
        );

        AccountEventPayload event = objectMapper.readValue(
                record.value(),
                AccountEventPayload.class
        );

        eventProcessingService.processEvent(event);

        UUID failedEventId = headerUuid(
            record,
            RecoveryHeaders.FAILED_EVENT_ID
        );
        UUID recoveryId = headerUuid(record, RecoveryHeaders.RECOVERY_ID);
        if (failedEventId != null && recoveryId != null) {
            recoveryTransactions.markRecovered(failedEventId, recoveryId);
        }
    }

    private UUID headerUuid(
            ConsumerRecord<String, String> record,
            String headerName) {
        org.apache.kafka.common.header.Header header =
            record.headers().lastHeader(headerName);
        if (header == null) {
            return null;
        }
        try {
            return UUID.fromString(
                new String(header.value(), StandardCharsets.UTF_8)
            );
        } catch (IllegalArgumentException exception) {
            log.warn("Ignoring malformed recovery correlation header");
            return null;
        }
    }
}