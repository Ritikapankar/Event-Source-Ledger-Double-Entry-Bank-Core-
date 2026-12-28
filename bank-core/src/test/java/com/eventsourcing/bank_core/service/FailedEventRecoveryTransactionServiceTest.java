package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.entity.FailedEventStatus;
import com.eventsourcing.bank_core.repository.FailedEventRepository;
import com.eventsourcing.bank_core.repository.ProcessedEventRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FailedEventRecoveryTransactionServiceTest {

    @Mock
    private FailedEventRepository failedEventRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @Mock
    private FailedEventValidator failedEventValidator;

    @InjectMocks
    private FailedEventRecoveryTransactionService recoveryService;

    private UUID failedEventId;
    private UUID accountId;
    private UUID recoveryId;

    private FailedEvent failedEvent;

    @BeforeEach
    void setUp() {

        failedEventId = UUID.randomUUID();
        accountId = UUID.randomUUID();
        recoveryId = UUID.randomUUID();

        failedEvent = FailedEvent.builder()
                .id(failedEventId)
                .accountId(accountId)
                .eventVersion(2L)
                .eventKey(accountId.toString())
                .payload("{\"eventType\":\"MONEY_DEPOSITED\"}")
                .status(FailedEventStatus.FAILED)
                .recoveryAttempts(0)
                .failedAt(LocalDateTime.now())
                .build();
    }

    private void mockFailedEvent() {

        when(failedEventRepository.findByIdForUpdate(failedEventId))
                .thenReturn(Optional.of(failedEvent));
    }

    private void prepareRecovery(FailedEventStatus status) {

        failedEvent.setStatus(status);
        failedEvent.setRecoveryId(recoveryId);
        failedEvent.setRecoveryAttempts(1);
        failedEvent.setRecoveryStartedAt(
                LocalDateTime.now().minusMinutes(5));
    }

    // Test 1: Successfully claim failed event
    @Test
    void shouldClaimFailedEventSuccessfully() {

        mockFailedEvent();

        var claim = recoveryService.claim(failedEventId);

        assertNotNull(claim);
        assertNotNull(claim.recoveryId());

        assertEquals(failedEventId, claim.failedEventId());

        assertEquals(failedEvent.getEventKey(),
                claim.eventKey());

        assertEquals(failedEvent.getPayload(),
                claim.payload());

        assertEquals(FailedEventStatus.REPROCESSING,
                failedEvent.getStatus());

        assertEquals(1, failedEvent.getRecoveryAttempts());

        assertEquals(claim.recoveryId(),
                failedEvent.getRecoveryId());

        assertNotNull(failedEvent.getRecoveryStartedAt());

        assertNull(failedEvent.getLastRecoveryError());

        verify(failedEventValidator).validate(failedEvent);
    }

    // Test 2: Failed event not found
    @Test
    void shouldRejectMissingFailedEvent() {

        when(failedEventRepository.findByIdForUpdate(failedEventId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> recoveryService.claim(failedEventId));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(failedEventValidator);
    }

    // Test 3: Recovery already in progress
    @Test
    void shouldRejectDuplicateRecovery() {

        prepareRecovery(FailedEventStatus.REPROCESSING);
        mockFailedEvent();

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> recoveryService.claim(failedEventId));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals(1, failedEvent.getRecoveryAttempts());

        verifyNoInteractions(failedEventValidator);
    }

    // Test 4: Maximum recovery attempts
    @Test
    void shouldRejectMaximumRecoveryAttempts() {

        failedEvent.setRecoveryAttempts(5);

        mockFailedEvent();

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> recoveryService.claim(failedEventId));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals("Maximum recovery attempts reached",
                exception.getReason());

        assertEquals(FailedEventStatus.FAILED,
                failedEvent.getStatus());

        assertEquals(5, failedEvent.getRecoveryAttempts());

        verifyNoInteractions(failedEventValidator);
    }

    // Test 5: Invalid payload
    @Test
    void shouldRejectInvalidPayload() {

        mockFailedEvent();

        when(failedEventValidator.validate(failedEvent))
                .thenThrow(new IllegalArgumentException(
                        "Invalid event payload"));

        assertThrows(IllegalArgumentException.class,
                () -> recoveryService.claim(failedEventId));

        assertEquals(FailedEventStatus.FAILED,
                failedEvent.getStatus());

        assertEquals(0, failedEvent.getRecoveryAttempts());

        assertNull(failedEvent.getRecoveryId());
    }

    // Test 6: Mark event as republished
    @Test
    void shouldMarkEventAsRepublished() {

        prepareRecovery(FailedEventStatus.REPROCESSING);
        mockFailedEvent();

        recoveryService.markRepublished(
                failedEventId, recoveryId);

        assertEquals(FailedEventStatus.REPUBLISHED,
                failedEvent.getStatus());

        assertNotNull(failedEvent.getRecoveryStartedAt());
    }

    // Test 7: Ignore incorrect recovery ID
    @Test
    void shouldIgnoreIncorrectRecoveryId() {

        prepareRecovery(FailedEventStatus.REPROCESSING);
        mockFailedEvent();

        recoveryService.markRepublished(
                failedEventId, UUID.randomUUID());

        assertEquals(FailedEventStatus.REPROCESSING,
                failedEvent.getStatus());
    }

    // Test 8: Record publishing failure
    @Test
    void shouldRecordPublishingFailure() {

        prepareRecovery(FailedEventStatus.REPROCESSING);
        mockFailedEvent();

        recoveryService.recordPublishFailure(
                failedEventId,
                recoveryId,
                "Kafka unavailable");

        assertEquals("Kafka unavailable",
                failedEvent.getLastRecoveryError());

        assertEquals(FailedEventStatus.REPROCESSING,
                failedEvent.getStatus());
    }

    // Test 9: Successfully recovered event
    @Test
    void shouldMarkEventAsRecovered() {

        prepareRecovery(FailedEventStatus.REPUBLISHED);
        failedEvent.setLastRecoveryError("Previous error");

        mockFailedEvent();

        recoveryService.markRecovered(
                failedEventId, recoveryId);

        assertEquals(FailedEventStatus.RECOVERED,
                failedEvent.getStatus());

        assertNotNull(failedEvent.getRecoveredAt());

        assertNull(failedEvent.getRecoveryStartedAt());

        assertNull(failedEvent.getLastRecoveryError());
    }

    // Test 10: Consumer completes before markRepublished
    @Test
    void shouldNotOverwriteRecoveredStatus() {

        prepareRecovery(FailedEventStatus.REPROCESSING);
        mockFailedEvent();

        recoveryService.markRecovered(
                failedEventId, recoveryId);

        recoveryService.markRepublished(
                failedEventId, recoveryId);

        assertEquals(FailedEventStatus.RECOVERED,
                failedEvent.getStatus());
    }

    // Test 11: Event processing fails again
    @Test
    void shouldMarkProcessingAsFailed() {

        prepareRecovery(FailedEventStatus.REPUBLISHED);
        mockFailedEvent();

        boolean result = recoveryService.markProcessingFailed(
                failedEventId,
                recoveryId,
                "Consumer processing failed");

        assertTrue(result);

        assertEquals(FailedEventStatus.FAILED,
                failedEvent.getStatus());

        assertNull(failedEvent.getRecoveryStartedAt());

        assertEquals("Consumer processing failed",
                failedEvent.getLastRecoveryError());
    }

    // Test 12: Ignore stale recovery attempt
    @Test
    void shouldIgnoreStaleRecoveryAttempt() {

        prepareRecovery(FailedEventStatus.REPUBLISHED);
        mockFailedEvent();

        boolean result = recoveryService.markProcessingFailed(
                failedEventId,
                UUID.randomUUID(),
                "Old recovery failure");

        assertFalse(result);

        assertEquals(FailedEventStatus.REPUBLISHED,
                failedEvent.getStatus());
    }

    // Test 13: Stuck event already processed
    @Test
    void shouldRecoverStuckEventWhenAlreadyProcessed() {

        prepareRecovery(FailedEventStatus.REPROCESSING);
        mockFailedEvent();

        when(processedEventRepository
                .existsByAccountIdAndEventVersion(accountId, 2L))
                .thenReturn(true);

        recoveryService.resolveStuck(
                failedEventId,
                LocalDateTime.now().minusMinutes(2));

        assertEquals(FailedEventStatus.RECOVERED,
                failedEvent.getStatus());

        assertNotNull(failedEvent.getRecoveredAt());

        assertNull(failedEvent.getRecoveryStartedAt());

        assertNull(failedEvent.getLastRecoveryError());
    }

    // Test 14: Stuck event not processed
    @Test
    void shouldMarkUnprocessedStuckEventAsFailed() {

        prepareRecovery(FailedEventStatus.REPUBLISHED);
        mockFailedEvent();

        when(processedEventRepository
                .existsByAccountIdAndEventVersion(accountId, 2L))
                .thenReturn(false);

        recoveryService.resolveStuck(
                failedEventId,
                LocalDateTime.now().minusMinutes(2));

        assertEquals(FailedEventStatus.FAILED,
                failedEvent.getStatus());

        assertNull(failedEvent.getRecoveryStartedAt());

        assertEquals(
                "Recovery timed out before consumer processing was confirmed",
                failedEvent.getLastRecoveryError());
    }

    // Test 15: Recovery has not timed out
    @Test
    void shouldIgnoreRecoveryBeforeTimeout() {

        prepareRecovery(FailedEventStatus.REPROCESSING);

        failedEvent.setRecoveryStartedAt(
                LocalDateTime.now().minusSeconds(30));

        mockFailedEvent();

        recoveryService.resolveStuck(
                failedEventId,
                LocalDateTime.now().minusMinutes(2));

        assertEquals(FailedEventStatus.REPROCESSING,
                failedEvent.getStatus());

        verifyNoInteractions(processedEventRepository);
    }

    // Test 16: Limit recovery error length
    @Test
    void shouldLimitRecoveryErrorLength() {

        prepareRecovery(FailedEventStatus.REPROCESSING);
        mockFailedEvent();

        recoveryService.recordPublishFailure(
                failedEventId,
                recoveryId,
                "A".repeat(1000));

        assertEquals(500,
                failedEvent.getLastRecoveryError().length());
    }
}