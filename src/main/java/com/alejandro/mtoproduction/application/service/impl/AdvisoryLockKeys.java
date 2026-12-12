package com.alejandro.mtoproduction.application.service.impl;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * La clave de un cerrojo de aviso de PostgreSQL ({@code pg_try_advisory_lock(bigint)}) a partir de su nombre
 * ({@code mto-production:stock-sync-retry}): los 64 bits altos de su SHA-256, como en mto-maintenance. Todos los
 * cerrojos de aviso de la base comparten un solo espacio de claves, y con 64 bits dos nombres distintos no dan
 * la misma en la practica.
 */
final class AdvisoryLockKeys {

    private AdvisoryLockKeys() {
    }

    static long of(String name) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest, 0, Long.BYTES).getLong();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is always available", impossible);
        }
    }
}
