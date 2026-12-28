package com.eventsourcing.bank_core.entity;

public enum OutboxStatus {
    PENDING,
    PUBLISHED,
    FAILED
}
