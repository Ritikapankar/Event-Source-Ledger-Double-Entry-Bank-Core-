package com.eventsourcing.bank_core.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.KafkaException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.eventsourcing.bank_core.dto.FailedEventResponse;
import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.entity.FailedEventStatus;
import com.eventsourcing.bank_core.repository.FailedEventRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FailedEventRecoveryService {

    private static final int STUCK_BATCH_SIZE = 100;
    private static final long RECOVERY_TIMEOUT_MINUTES = 2;

    private final FailedEventRepository failedEventRepository;
    private final FailedEventRecoveryTransactionService recoveryTransactions;
    private final KafkaProducerService kafkaProducerService;

    @Transactional(readOnly = true)
    public Page<FailedEventResponse> listFailedEvents(
            FailedEventStatus status,
            Pageable pageable) {
        Pageable boundedPage = PageRequest.of(
            pageable.getPageNumber(),
            Math.max(1, Math.min(pageable.getPageSize(), 100)),
            pageable.getSort()
        );

        Page<FailedEvent> events = status == null
            ? failedEventRepository.findAllByOrderByFailedAtDesc(boundedPage)
            : failedEventRepository.findByStatusOrderByFailedAtDesc(
                status,
                boundedPage
            );
        return events.map(FailedEventResponse::from);
    }

    public FailedEventResponse recover(UUID failedEventId) {
        FailedEventRecoveryTransactionService.RecoveryClaim claim =
            recoveryTransactions.claim(failedEventId);
        try {
            kafkaProducerService.republishFailedEvent(
                claim.eventKey(),
                claim.payload(),
                claim.failedEventId(),
                claim.recoveryId()
            );
        } catch (KafkaException | IllegalStateException exception) {
            recoveryTransactions.recordPublishFailure(
                claim.failedEventId(),
                claim.recoveryId(),
                exception.getClass().getSimpleName()
            );
            throw exception;
        }

        recoveryTransactions.markRepublished(
            claim.failedEventId(),
            claim.recoveryId()
        );
        return getRecoveryStatus(claim.failedEventId());
    }

    @Transactional(readOnly = true)
    public FailedEventResponse getRecoveryStatus(UUID failedEventId) {
        FailedEvent event = failedEventRepository.findById(failedEventId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Failed event not found"
            ));
        return FailedEventResponse.from(event);
    }

    @Scheduled(fixedDelayString = "${bank.recovery.stuck-check-interval:60000}")
    public void resolveStuckRecoveries() {
        LocalDateTime cutoff = LocalDateTime.now()
            .minusMinutes(RECOVERY_TIMEOUT_MINUTES);
        for (FailedEventStatus status : List.of(
                FailedEventStatus.REPROCESSING,
                FailedEventStatus.REPUBLISHED)) {
            List<FailedEvent> stuckEvents =
                failedEventRepository.findByStatusAndRecoveryStartedAtBefore(
                    status,
                    cutoff,
                    PageRequest.of(0, STUCK_BATCH_SIZE)
                );
            for (FailedEvent event : stuckEvents) {
                recoveryTransactions.resolveStuck(event.getId(), cutoff);
            }
        }
    }
}
