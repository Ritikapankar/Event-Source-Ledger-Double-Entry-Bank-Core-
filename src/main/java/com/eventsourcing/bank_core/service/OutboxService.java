package com.eventsourcing.bank_core.service;

import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.stereotype.Service;
import lombok.Builder;
import com.eventsourcing.bank_core.entity.OutboxEvent;
import com.eventsourcing.bank_core.entity.OutboxStatus;
import com.eventsourcing.bank_core.repository.OutboxRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class OutboxService {
 
  public final OutboxRepository outboxRepository;
  private final ObjectMapper objectMapper;
  
  @Transactional(propagation = Propagation.MANDATORY)
  public void saveEvent(
       UUID aggregateId,
         String aggregateType,
            String eventType,
            Object payload) {
  
        try {
            String jsonPayload = objectMapper.writeValueAsString(payload);

             OutboxEvent event = OutboxEvent.builder()
                    .aggregateId(aggregateId)
                    .aggregateType(aggregateType)
                    .eventType(eventType)
                    .payload(jsonPayload)
                    .status(OutboxStatus.PENDING)
                    .retryCount(0)
                    .build();
            outboxRepository.save(event);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to serialize payload", e);
        
        }
     
}
}