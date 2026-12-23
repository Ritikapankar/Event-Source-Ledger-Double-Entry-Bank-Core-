package com.eventsourcing.bank_core.entity;

public enum FailedEventStatus {

    FAILED,
    REPROCESSING,
    REPUBLISHED,
    RECOVERED
}