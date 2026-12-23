package com.eventsourcing.bank_core.service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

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
}
