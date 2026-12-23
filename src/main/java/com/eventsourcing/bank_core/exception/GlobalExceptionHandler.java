package com.eventsourcing.bank_core.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler {
    
 @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<String> handleOptimisticLocking(
        ConcurrencyFailureException ex) {

        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body("Account was modified by another transaction. Please retry the operation.");

}

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleInvalidRequest(
            IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataConflict(
            DataIntegrityViolationException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body("The operation conflicts with an existing record.");
    }
}
