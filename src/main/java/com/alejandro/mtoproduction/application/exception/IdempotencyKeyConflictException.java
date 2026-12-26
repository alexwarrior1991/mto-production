package com.alejandro.mtoproduction.application.exception;

/** 409 {@code IDEM-001}: la misma {@code Idempotency-Key} ya se uso con otra peticion. No se escribe nada. */
public class IdempotencyKeyConflictException extends BusinessException {

    public IdempotencyKeyConflictException(String message) {
        super(message);
    }
}
