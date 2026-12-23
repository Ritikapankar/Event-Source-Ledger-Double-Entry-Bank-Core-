package com.eventsourcing.bank_core.service;

import com.eventsourcing.bank_core.dto.FailedEventResponse;
import com.eventsourcing.bank_core.entity.FailedEvent;
import com.eventsourcing.bank_core.entity.FailedEventStatus;
import com.eventsourcing.bank_core.repository.FailedEventRepository;
import com.eventsourcing.bank_core.service
        .FailedEventRecoveryTransactionService.RecoveryClaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.KafkaException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FailedEventRecoveryServiceTest {

    @Mock
    private FailedEventRepository failedEventRepository;

    @Mock
    private FailedEventRecoveryTransactionService recoveryTransactions;

    @Mock
    private KafkaProducerService kafkaProducerService;

    @InjectMocks
    private FailedEventRecoveryService recoveryService;

    private UUID failedEventId;
    private UUID recoveryId;
    private UUID accountId;

    private FailedEvent failedEvent;
    private RecoveryClaim claim;

    private String payload;
    private String eventKey;

    @BeforeEach
    void setUp() {

        failedEventId = UUID.randomUUID();
        recoveryId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        eventKey = accountId.toString();
        payload = "{\"eventType\":\"MONEY_DEPOSITED\"}";

        failedEvent = FailedEvent.builder()
                .id(failedEventId)
                .accountId(accountId)
                .eventVersion(2L)
                .eventKey(eventKey)
                .payload(payload)
                .topic("account-events.DLT")
                .status(FailedEventStatus.FAILED)
                .recoveryAttempts(0)
                .failedAt(LocalDateTime.now())
                .build();

        claim = new RecoveryClaim(
                failedEventId,
                recoveryId,
                eventKey,
                payload
        );
    }

    // Test 1: Successful recovery
    @Test
    void shouldRecoverFailedEventSuccessfully() {

        when(recoveryTransactions.claim(failedEventId))
                .thenReturn(claim);

        failedEvent.setStatus(FailedEventStatus.REPUBLISHED);
        failedEvent.setRecoveryId(recoveryId);
        failedEvent.setRecoveryAttempts(1);

        when(failedEventRepository.findById(failedEventId))
                .thenReturn(Optional.of(failedEvent));

        FailedEventResponse response =
                recoveryService.recover(failedEventId);

        assertNotNull(response);

        InOrder order = inOrder(
                recoveryTransactions,
                kafkaProducerService,
                failedEventRepository);

        order.verify(recoveryTransactions)
                .claim(failedEventId);

        order.verify(kafkaProducerService)
                .republishFailedEvent(
                        eventKey,
                        payload,
                        failedEventId,
                        recoveryId);

        order.verify(recoveryTransactions)
                .markRepublished(failedEventId, recoveryId);

        order.verify(failedEventRepository)
                .findById(failedEventId);

        verify(recoveryTransactions, never())
                .recordPublishFailure(
                        any(UUID.class),
                        any(UUID.class),
                        anyString());
    }

    // Test 2: Kafka publishing failure
    @Test
    void shouldRecordKafkaPublishingFailure() {

        when(recoveryTransactions.claim(failedEventId))
                .thenReturn(claim);

        doThrow(new KafkaException("Kafka unavailable"))
                .when(kafkaProducerService)
                .republishFailedEvent(
                        eventKey,
                        payload,
                        failedEventId,
                        recoveryId);

        assertThrows(KafkaException.class,
                () -> recoveryService.recover(failedEventId));

        verify(recoveryTransactions)
                .recordPublishFailure(
                        failedEventId,
                        recoveryId,
                        "KafkaException");

        verify(recoveryTransactions, never())
                .markRepublished(
                        any(UUID.class),
                        any(UUID.class));

        verifyNoInteractions(failedEventRepository);
    }

    // Test 3: Producer IllegalStateException
    @Test
    void shouldHandleProducerFailure() {

        when(recoveryTransactions.claim(failedEventId))
                .thenReturn(claim);

        doThrow(new IllegalStateException(
                "Kafka recovery publishing failed"))
                .when(kafkaProducerService)
                .republishFailedEvent(
                        eventKey,
                        payload,
                        failedEventId,
                        recoveryId);

        assertThrows(IllegalStateException.class,
                () -> recoveryService.recover(failedEventId));

        verify(recoveryTransactions)
                .recordPublishFailure(
                        failedEventId,
                        recoveryId,
                        "IllegalStateException");

        verify(recoveryTransactions, never())
                .markRepublished(
                        any(UUID.class),
                        any(UUID.class));

        verifyNoInteractions(failedEventRepository);
    }

    // Test 4: Failed event not found during claim
    @Test
    void shouldRejectRecoveryWhenEventNotFound() {

        when(recoveryTransactions.claim(failedEventId))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Failed event not found"));

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> recoveryService.recover(failedEventId));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(
                kafkaProducerService,
                failedEventRepository);
    }

    // Test 5: Recovery already in progress
    @Test
    void shouldRejectRecoveryAlreadyInProgress() {

        when(recoveryTransactions.claim(failedEventId))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Failed event is not available for recovery"));

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> recoveryService.recover(failedEventId));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        verifyNoInteractions(
                kafkaProducerService,
                failedEventRepository);
    }

    // Test 6: Invalid payload
    @Test
    void shouldNotPublishInvalidPayload() {

        when(recoveryTransactions.claim(failedEventId))
                .thenThrow(new IllegalArgumentException(
                        "Invalid event payload"));

        assertThrows(IllegalArgumentException.class,
                () -> recoveryService.recover(failedEventId));

        verifyNoInteractions(
                kafkaProducerService,
                failedEventRepository);
    }

    // Test 7: Maximum recovery attempts
    @Test
    void shouldRejectMaximumRecoveryAttempts() {

        when(recoveryTransactions.claim(failedEventId))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Maximum recovery attempts reached"));

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> recoveryService.recover(failedEventId));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals("Maximum recovery attempts reached",
                exception.getReason());

        verifyNoInteractions(
                kafkaProducerService,
                failedEventRepository);
    }

    // Test 8: Get recovery status
    @Test
    void shouldReturnRecoveryStatus() {

        when(failedEventRepository.findById(failedEventId))
                .thenReturn(Optional.of(failedEvent));

        FailedEventResponse response =
                recoveryService.getRecoveryStatus(failedEventId);

        assertNotNull(response);

        verify(failedEventRepository)
                .findById(failedEventId);

        verifyNoInteractions(
                kafkaProducerService,
                recoveryTransactions);
    }

    // Test 9: Recovery status not found
    @Test
    void shouldRejectMissingRecoveryStatus() {

        when(failedEventRepository.findById(failedEventId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> recoveryService
                                .getRecoveryStatus(failedEventId));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());
    }

    // Test 10: List all failed events
    @Test
    void shouldListAllFailedEvents() {

        PageRequest pageable = PageRequest.of(0, 10);

        when(failedEventRepository
                .findAllByOrderByFailedAtDesc(pageable))
                .thenReturn(new PageImpl<>(List.of(failedEvent)));

        Page<FailedEventResponse> response =
                recoveryService.listFailedEvents(null, pageable);

        assertEquals(1, response.getTotalElements());
        assertEquals(1, response.getContent().size());
    }

    // Test 11: Filter events by status
    @Test
    void shouldFilterFailedEventsByStatus() {

        PageRequest pageable = PageRequest.of(0, 10);

        when(failedEventRepository
                .findByStatusOrderByFailedAtDesc(
                        FailedEventStatus.FAILED,
                        pageable))
                .thenReturn(new PageImpl<>(List.of(failedEvent)));

        Page<FailedEventResponse> response =
                recoveryService.listFailedEvents(
                        FailedEventStatus.FAILED,
                        pageable);

        assertEquals(1, response.getTotalElements());

        verify(failedEventRepository)
                .findByStatusOrderByFailedAtDesc(
                        FailedEventStatus.FAILED,
                        pageable);
    }

    // Test 12: Maximum page size
    @Test
    void shouldLimitPageSizeTo100() {

        PageRequest requestedPage = PageRequest.of(0, 500);
        PageRequest boundedPage = PageRequest.of(0, 100);

        when(failedEventRepository
                .findAllByOrderByFailedAtDesc(boundedPage))
                .thenReturn(Page.empty(boundedPage));

        recoveryService.listFailedEvents(null, requestedPage);

        verify(failedEventRepository)
                .findAllByOrderByFailedAtDesc(boundedPage);
    }

    // Test 13: Resolve stuck recoveries
    @Test
    void shouldResolveStuckRecoveries() {

        UUID republishedEventId = UUID.randomUUID();

        failedEvent.setStatus(FailedEventStatus.REPROCESSING);

        FailedEvent republishedEvent = FailedEvent.builder()
                .id(republishedEventId)
                .status(FailedEventStatus.REPUBLISHED)
                .build();

        when(failedEventRepository
                .findByStatusAndRecoveryStartedAtBefore(
                        eq(FailedEventStatus.REPROCESSING),
                        any(LocalDateTime.class),
                        eq(PageRequest.of(0, 100))))
                .thenReturn(List.of(failedEvent));

        when(failedEventRepository
                .findByStatusAndRecoveryStartedAtBefore(
                        eq(FailedEventStatus.REPUBLISHED),
                        any(LocalDateTime.class),
                        eq(PageRequest.of(0, 100))))
                .thenReturn(List.of(republishedEvent));

        recoveryService.resolveStuckRecoveries();

        verify(recoveryTransactions)
                .resolveStuck(
                        eq(failedEventId),
                        any(LocalDateTime.class));

        verify(recoveryTransactions)
                .resolveStuck(
                        eq(republishedEventId),
                        any(LocalDateTime.class));

        verifyNoInteractions(kafkaProducerService);
    }

    // Test 14: No stuck recoveries
    @Test
    void shouldDoNothingWhenNoStuckRecoveriesExist() {

        when(failedEventRepository
                .findByStatusAndRecoveryStartedAtBefore(
                        any(FailedEventStatus.class),
                        any(LocalDateTime.class),
                        eq(PageRequest.of(0, 100))))
                .thenReturn(List.of());

        recoveryService.resolveStuckRecoveries();

        verifyNoInteractions(
                recoveryTransactions,
                kafkaProducerService);
    }
}