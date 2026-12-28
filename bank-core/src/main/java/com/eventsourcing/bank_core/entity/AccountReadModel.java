package com.eventsourcing.bank_core.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "account_read_model")
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AccountReadModel {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String accountNumber;

    @Column(nullable = false)
    private String accountHolderName;

    @Enumerated(EnumType.STRING)
    private AccountType accountType;

    @Column(nullable = false, precision = 30, scale = 10)
    private BigDecimal balance;

    @Column (name = "last_event_version")
    private Long lastEventVersion;

    @Enumerated(EnumType.STRING)
    private AccountStatus status;

    private LocalDateTime createdAt;

    private LocalDateTime lastUpdatedAt;
}