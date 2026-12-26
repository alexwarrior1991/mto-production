package com.alejandro.mtoproduction.application.service;

/** Olvida las claves de idempotencia que ya no protegen de nada. */
public interface IdempotencyPurgeService {

    /** Borra las usadas por primera vez hace mas de {@code app.idempotency.retention}. Devuelve cuantas. */
    int purge();
}
