package com.eventsourcing.bank_core.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(
    name = "failed_events",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {
            "topic", "partition_number", "kafka_offset"
        }
    )
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FailedEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID accountId;

    private Long eventVersion;

    private String eventKey;

    @Column(nullable = false)
    private String topic;

    @Column(name = "partition_number")
    private int partitionNumber;

    @Column(name = "kafka_offset")
    private long kafkaOffset;

    @Column(columnDefinition = "TEXT")
    private String payload;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FailedEventStatus status;

    private int recoveryAttempts;

    private LocalDateTime recoveryStartedAt;

    private UUID recoveryId;

    @Column(columnDefinition = "TEXT")
    private String lastRecoveryError;

    private LocalDateTime failedAt;

    private LocalDateTime recoveredAt;

    @Version
    private Long version;

    @PrePersist
    protected void prePersist() {

        if (failedAt == null) {
            failedAt = LocalDateTime.now();
        }

        if (status == null) {
            status = FailedEventStatus.FAILED;
        }
    }
}