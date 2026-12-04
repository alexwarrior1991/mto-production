package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import com.alejandro.mtoproduction.infrastructure.messaging.outbox.OutboxMessage;
import org.hibernate.annotations.Immutable;
import org.hibernate.envers.Audited;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Que se audita y que no, a proposito (docs/07-auditing.md). Una entidad que gana {@code @Audited} sin
 * su gemela {@code _aud} impide arrancar con {@code ddl-auto: validate}; una que lo pierde deja de
 * tener historial sin que nadie lo note.
 */
class JpaEntityModelTest {

    @Test
    void theEntitiesWrittenThroughTheApiAreAudited() {
        for (Class<?> type : List.of(WorkActivity.class, WireRun.class)) {
            assertTrue(type.isAnnotationPresent(Audited.class), type.getSimpleName());
        }
    }

    /**
     * Las fotos de mto-configuration y de mto-resources solo las escribe el SQL nativo con su marca de la
     * secuencia: ni se auditan (Envers no lo veria) ni Hibernate las puede actualizar.
     */
    @Test
    void theSnapshotsOfOtherServicesAreReadOnlyForHibernate() {
        for (Class<?> type : List.of(WorkElement.class, ProductionTeam.class)) {
            assertFalse(type.isAnnotationPresent(Audited.class), type.getSimpleName());
            assertTrue(type.isAnnotationPresent(Immutable.class), type.getSimpleName());
            assertEquals(Object.class, type.getSuperclass(), type.getSimpleName() + " is not an AuditableEntity");
        }
    }

    @Test
    void theTablesOnlyNativeSqlWritesAreNotAudited() {
        for (Class<?> type : List.of(InboxMessage.class, OutboxMessage.class)) {
            assertFalse(type.isAnnotationPresent(Audited.class), type.getSimpleName());
        }
        assertNull(AuditableEntity.class.getAnnotation(Audited.class), "On each entity, never on the base class");
    }
}
