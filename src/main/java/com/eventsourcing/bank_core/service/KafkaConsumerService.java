package com.eventsourcing.bank_core.service;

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
    }
}