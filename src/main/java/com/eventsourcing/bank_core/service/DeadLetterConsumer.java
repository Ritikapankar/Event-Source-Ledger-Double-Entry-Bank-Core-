package com.eventsourcing.bank_core.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.eventsourcing.bank_core.dto.AccountEventPayload;
import com.eventsourcing.bank_core.repository.FailedEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeadLetterConsumer {

    private final FailedEventRepository failedEventRepository;
    private final ObjectMapper objectMapper;
    private final FailedEventRecoveryTransactionService recoveryTransactions;

    @KafkaListener(
        topics = "account-events.DLT",
        groupId = "bank-dlt-import-v1",
        containerFactory = "dltKafkaListenerContainerFactory",
        autoStartup = "${bank.recovery.dlt-import.enabled:true}"
    )
    @Transactional
    public void consumeDeadLetter(
            ConsumerRecord<String, String> record) {

        UUID failedEventId = headerUuid(record, RecoveryHeaders.FAILED_EVENT_ID);
        UUID recoveryId = headerUuid(record, RecoveryHeaders.RECOVERY_ID);
        if (failedEventId != null && failedEventRepository.existsById(failedEventId)) {
            recoveryTransactions.markProcessingFailed(
                failedEventId,
                recoveryId,
                extractErrorMessage(record)
            );
            return;
        }

        UUID accountId = null;
        Long eventVersion = null;
        if (record.value() != null) {
            try {
                AccountEventPayload event =
                    objectMapper.readValue(
                        record.value(),
                        AccountEventPayload.class
                    );

                if (event != null) {
                    accountId = event.accountId();
                    eventVersion = event.eventVersion();
                }
            } catch (JsonProcessingException e) {
                log.warn("Malformed DLT event preserved for investigation");
            }
        }

        int imported = failedEventRepository.importDltRecordIfAbsent(
            UUID.randomUUID(),
            accountId,
            eventVersion,
            record.key(),
            record.topic(),
            record.partition(),
            record.offset(),
            record.value(),
            extractErrorMessage(record)
        );
        if (imported == 0) {
            log.info("Duplicate DLT record skipped");
        } else {
            log.info(
                "Failed event imported: partition={}, offset={}",
                record.partition(),
                record.offset()
            );
        }
    }

    private UUID headerUuid(
            ConsumerRecord<String, String> record,
            String headerName) {
        Header header = record.headers().lastHeader(headerName);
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

    private String extractErrorMessage(
            ConsumerRecord<String, String> record) {

        Header header = record.headers().lastHeader(KafkaHeaders.DLT_EXCEPTION_FQCN);
        if (header == null) {
            return "Unknown processing failure";
        }
        String errorType = new String(header.value(), StandardCharsets.UTF_8);
        return errorType.length() <= 500
            ? errorType
            : errorType.substring(0, 500);
    }
}