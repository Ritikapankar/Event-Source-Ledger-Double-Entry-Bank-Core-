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

    private static final long INITIAL_DELAY = 5;
    private static final long MAX_DELAY = 300;

    @Scheduled(fixedDelay = 5000)
    public void publishPendingEvents() {

        List<OutboxEvent> events =
                outboxRepository
                .findTop100ByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(
                        OutboxStatus.PENDING,
                        LocalDateTime.now()
                );

        for (OutboxEvent event : events) {

            try {

                kafkaProducerService.publishEvent(
                        event.getAggregateId(),
                        event.getPayload()
                );

                event.setStatus(OutboxStatus.PUBLISHED);
                event.setPublishedAt(LocalDateTime.now());
                event.setNextRetryAt(null);

                outboxRepository.save(event);

                log.info(
                        "Published event with ID: {}",
                        event.getId()
                );

            } catch (Exception e) {

                int retryCount = event.getRetryCount() + 1;

                long delay = calculateRetryDelay(retryCount);

                event.setStatus(OutboxStatus.PENDING);
                event.setPublishedAt(null);
                event.setRetryCount(retryCount);

                event.setNextRetryAt(
                        LocalDateTime.now().plusSeconds(delay)
                );

                outboxRepository.save(event);

                log.error(
                        "Publishing failed: eventId={}, retryCount={}, nextRetryAt={}, delay={} seconds",
                        event.getId(),
                        retryCount,
                        event.getNextRetryAt(),
                        delay,
                        e
                );

                break;
            }
        }
    }

    private long calculateRetryDelay(int retryCount) {

        int exponent = Math.min(
                Math.max(retryCount - 1, 0),
                6
        );

        long delay = INITIAL_DELAY * (1L << exponent);

        return Math.min(delay, MAX_DELAY);
    }
}