package com.eventsourcing.bank_core.service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.springframework.stereotype.Service;
import org.springframework.kafka.core.KafkaTemplate;
import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class KafkaProducerService {
    
     private final KafkaTemplate<String, String> kafkaTemplate;

     private static final String TOPIC = "account-events";

     public void publishEvent(UUID accountId, String payload){
        try{
             kafkaTemplate.send(
                TOPIC, 
                 accountId.toString(), 
                    payload
             ).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
           
             Thread.currentThread().interrupt();
              throw new IllegalStateException("kafka publishing interrupted", e);
        } catch (Exception e) {
             throw new IllegalStateException("kafka publishing failed", e);
        }
     }

     public void republishFailedEvent(
             String eventKey,
             String payload,
             UUID failedEventId,
             UUID recoveryId) {
        ProducerRecord<String, String> record = new ProducerRecord<>(
            TOPIC,
            null,
            null,
            eventKey,
            payload
        );
        record.headers().add(new RecordHeader(
            RecoveryHeaders.FAILED_EVENT_ID,
            failedEventId.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)
        ));
        record.headers().add(new RecordHeader(
            RecoveryHeaders.RECOVERY_ID,
            recoveryId.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)
        ));

        try {
            kafkaTemplate.send(record).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(
                "Kafka recovery publishing interrupted",
                exception
            );
        } catch (Exception exception) {
            throw new IllegalStateException(
                "Kafka recovery publishing failed",
                exception
            );
        }
     }
}
