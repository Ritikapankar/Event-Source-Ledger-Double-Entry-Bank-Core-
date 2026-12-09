package com.eventsourcing.bank_core.service;

import java.nio.charset.StandardCharsets;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.eventsourcing.bank_core.dto.AccountEventPayload;
import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.entity.FailedEventStatus;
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

    @Transactional
    @KafkaListener(
        topics = "account-events.DLT",
        groupId = "bank-dlt-monitor"
    )
    public void consumeDeadLetter(
            ConsumerRecord<String, String> record) {

        boolean exists = failedEventRepository
            .existsByTopicAndPartitionNumberAndKafkaOffset(
                record.topic(),
                record.partition(),
                record.offset()
            );

        if (exists) {
            log.info("Duplicate DLT record skipped");
            return;
        }

        FailedEvent failedEvent = FailedEvent.builder()
            .eventKey(record.key())
            .topic(record.topic())
            .partitionNumber(record.partition())
            .kafkaOffset(record.offset())
            .payload(record.value())
            .errorMessage(extractErrorMessage(record))
            .status(FailedEventStatus.FAILED)
            .recoveryAttempts(0)
            .build();

        if (record.value() != null) {
            try {
                AccountEventPayload event =
                    objectMapper.readValue(
                        record.value(),
                        AccountEventPayload.class
                    );

                if (event != null) {
                    failedEvent.setAccountId(event.accountId());
                    failedEvent.setEventVersion(event.eventVersion());
                }

            } catch (JsonProcessingException e) {

                log.warn(
                    "Malformed DLT event preserved for investigation"
                );
            }
        }

        failedEventRepository.save(failedEvent);

        log.info(
            "Failed event stored: partition={}, offset={}",
            record.partition(),
            record.offset()
        );
    }

    private String extractErrorMessage(
            ConsumerRecord<String, String> record) {

        Header header = record.headers().lastHeader(
            KafkaHeaders.DLT_EXCEPTION_FQCN
        );

        return header != null
            ? new String(
                header.value(),
                StandardCharsets.UTF_8
            )
            : "Unknown processing failure";
    }
}