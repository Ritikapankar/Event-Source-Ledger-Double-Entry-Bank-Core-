package com.eventsourcing.bank_core.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.entity.FailedEventStatus;
import com.eventsourcing.bank_core.repository.FailedEventRepository;
import com.eventsourcing.bank_core.repository.ProcessedEventRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FailedEventRecoveryTransactionService {

    private static final int MAX_RECOVERY_ATTEMPTS = 5;

    private final FailedEventRepository failedEventRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final FailedEventValidator failedEventValidator;

    @Transactional
    public RecoveryClaim claim(UUID failedEventId) {
        FailedEvent failedEvent = getForUpdate(failedEventId);

        if (failedEvent.getStatus() != FailedEventStatus.FAILED) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Failed event is not available for recovery"
            );
        }

        if (failedEvent.getRecoveryAttempts() >= MAX_RECOVERY_ATTEMPTS) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Maximum recovery attempts reached"
            );
        }

        failedEventValidator.validate(failedEvent);

        UUID recoveryId = UUID.randomUUID();
        failedEvent.setRecoveryId(recoveryId);
        failedEvent.setRecoveryAttempts(failedEvent.getRecoveryAttempts() + 1);
        failedEvent.setRecoveryStartedAt(LocalDateTime.now());
        failedEvent.setLastRecoveryError(null);
        failedEvent.setStatus(FailedEventStatus.REPROCESSING);

        return new RecoveryClaim(
            failedEvent.getId(),
            recoveryId,
            failedEvent.getEventKey(),
            failedEvent.getPayload()
        );
    }

    @Transactional
    public void markRepublished(UUID failedEventId, UUID recoveryId) {
        FailedEvent failedEvent = getForUpdate(failedEventId);
        if (matchesAttempt(failedEvent, recoveryId)
                && failedEvent.getStatus() == FailedEventStatus.REPROCESSING) {
            failedEvent.setStatus(FailedEventStatus.REPUBLISHED);
            failedEvent.setRecoveryStartedAt(LocalDateTime.now());
        }
    }

    @Transactional
    public void recordPublishFailure(
            UUID failedEventId,
            UUID recoveryId,
            String error) {
        FailedEvent failedEvent = getForUpdate(failedEventId);
        if (matchesAttempt(failedEvent, recoveryId)
                && failedEvent.getStatus() == FailedEventStatus.REPROCESSING) {
            failedEvent.setLastRecoveryError(safeError(error));
        }
    }

    @Transactional
    public void markRecovered(UUID failedEventId, UUID recoveryId) {
        FailedEvent failedEvent = getForUpdate(failedEventId);
        if (!matchesAttempt(failedEvent, recoveryId)
                || failedEvent.getStatus() == FailedEventStatus.RECOVERED) {
            return;
        }

        if (failedEvent.getStatus() != FailedEventStatus.REPROCESSING
                && failedEvent.getStatus() != FailedEventStatus.REPUBLISHED
                && failedEvent.getStatus() != FailedEventStatus.FAILED) {
            return;
        }

        failedEvent.setStatus(FailedEventStatus.RECOVERED);
        failedEvent.setRecoveredAt(LocalDateTime.now());
        failedEvent.setRecoveryStartedAt(null);
        failedEvent.setLastRecoveryError(null);
    }

    @Transactional
    public boolean markProcessingFailed(
            UUID failedEventId,
            UUID recoveryId,
            String error) {
        FailedEvent failedEvent = failedEventRepository
            .findByIdForUpdate(failedEventId)
            .orElse(null);
        if (failedEvent == null
                || !matchesAttempt(failedEvent, recoveryId)
                || (failedEvent.getStatus() != FailedEventStatus.REPROCESSING
                    && failedEvent.getStatus() != FailedEventStatus.REPUBLISHED)) {
            return false;
        }

        failedEvent.setStatus(FailedEventStatus.FAILED);
        failedEvent.setRecoveryStartedAt(null);
        failedEvent.setLastRecoveryError(safeError(error));
        return true;
    }

    @Transactional
    public void resolveStuck(UUID failedEventId, LocalDateTime cutoff) {
        FailedEvent failedEvent = failedEventRepository
            .findByIdForUpdate(failedEventId)
            .orElse(null);
        if (failedEvent == null
                || failedEvent.getRecoveryStartedAt() == null
                || !failedEvent.getRecoveryStartedAt().isBefore(cutoff)
                || (failedEvent.getStatus() != FailedEventStatus.REPROCESSING
                    && failedEvent.getStatus() != FailedEventStatus.REPUBLISHED)) {
            return;
        }

        boolean alreadyProcessed = failedEvent.getAccountId() != null
            && failedEvent.getEventVersion() != null
            && processedEventRepository.existsByAccountIdAndEventVersion(
                failedEvent.getAccountId(),
                failedEvent.getEventVersion()
            );

        if (alreadyProcessed) {
            failedEvent.setStatus(FailedEventStatus.RECOVERED);
            failedEvent.setRecoveredAt(LocalDateTime.now());
            failedEvent.setLastRecoveryError(null);
        } else {
            failedEvent.setStatus(FailedEventStatus.FAILED);
            failedEvent.setLastRecoveryError(
                "Recovery timed out before consumer processing was confirmed"
            );
        }
        failedEvent.setRecoveryStartedAt(null);
    }

    private FailedEvent getForUpdate(UUID id) {
        return failedEventRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Failed event not found"
            ));
    }

    private boolean matchesAttempt(FailedEvent failedEvent, UUID recoveryId) {
        return recoveryId != null && recoveryId.equals(failedEvent.getRecoveryId());
    }

    private String safeError(String error) {
        if (error == null || error.isBlank()) {
            return "Kafka recovery publishing failed";
        }
        return error.length() <= 500 ? error : error.substring(0, 500);
    }

    public record RecoveryClaim(
        UUID failedEventId,
        UUID recoveryId,
        String eventKey,
        String payload
    ) {
    }
}
