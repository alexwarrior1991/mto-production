package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import com.alejandro.mtoproduction.infrastructure.messaging.outbox.OutboxMessage;
import org.hibernate.envers.Audited;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Que se audita y que no, a proposito (docs/07-auditing.md). Una entidad que gana {@code @Audited} sin
 * su gemela {@code _aud} impide arrancar con {@code ddl-auto: validate}; una que lo pierde deja de
 * tener historial sin que nadie lo note.
 */
class JpaEntityModelTest {

    @Test
    void theTablesOnlyNativeSqlWritesAreNotAudited() {
        for (Class<?> type : List.of(InboxMessage.class, OutboxMessage.class)) {
            assertFalse(type.isAnnotationPresent(Audited.class), type.getSimpleName());
        }
        assertNull(AuditableEntity.class.getAnnotation(Audited.class), "On each entity, never on the base class");
    }
}
