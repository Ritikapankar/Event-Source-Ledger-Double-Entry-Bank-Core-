package com.eventsourcing.bank_core.service;

final class RecoveryHeaders {

    static final String FAILED_EVENT_ID = "bank-failed-event-id";
    static final String RECOVERY_ID = "bank-recovery-id";

    private RecoveryHeaders() {
    }
}
