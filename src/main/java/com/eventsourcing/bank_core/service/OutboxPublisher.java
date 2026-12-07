package com.eventsourcing.bank_core.service;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import com.eventsourcing.bank_core.entity.OutboxEvent;
import com.eventsourcing.bank_core.entity.OutboxStatus;
import com.eventsourcing.bank_core.repository.OutboxRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service 
@RequiredArgsConstructor 
@Slf4j 
public class OutboxPublisher {
    
   private final OutboxRepository outboxRepository;
     private final KafkaProducerService kafkaProducerService;

     @Scheduled (fixedDelay = 5000)
     public void publishPendingEvents(){

         List<OutboxEvent> events = outboxRepository.findTop100ByStatusOrderByCreatedAtAsc(
            OutboxStatus.PENDING
         );

           for(OutboxEvent event : events){
            
            try{

                 kafkaProducerService.publishEvent(
                    event.getAggregateId(),
                     event.getPayload()
                 );

                    event.setStatus(OutboxStatus.PUBLISHED);
                    event.setPublishedAt(LocalDateTime.now());

                    outboxRepository.save(event);

                    log.info("Published event with ID: {}", event.getId());
            } catch (Exception e) {

    event.setStatus(OutboxStatus.PENDING);
    event.setPublishedAt(null);

    event.setRetryCount(event.getRetryCount() + 1);

    outboxRepository.save(event);

    log.error(
        "Event publishing failed: {}",
        event.getId(), e
    );

    break;
}
            }
           }
     }

