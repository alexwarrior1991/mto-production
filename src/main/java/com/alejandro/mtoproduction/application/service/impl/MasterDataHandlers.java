package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.MasterDataOperation;

/** Lo que comparten los manejadores de los datos maestros de {@code mto-configuration}. */
final class MasterDataHandlers {

    private MasterDataHandlers() {
    }

    static boolean isDeleted(IncomingEvent event) {
        return MasterDataOperation.DELETED.routingValue().equals(event.eventName());
    }

    /** {@code created}, {@code updated} o {@code deleted}; cualquier otra operacion no dice nada aqui. */
    static boolean isKnown(IncomingEvent event) {
        return isDeleted(event)
                || MasterDataOperation.CREATED.routingValue().equals(event.eventName())
                || MasterDataOperation.UPDATED.routingValue().equals(event.eventName());
    }

    /** El id de lo que cambio en {@code mto-configuration}. Sin el, el evento no se puede aplicar y va a la DLQ. */
    static long sourceId(IncomingEvent event) {
        return EventValues.id(event.values().get("id")).or(() -> EventValues.id(event.entityId()))
                .orElseThrow(() -> new IllegalArgumentException("Event of a " + event.entityName() + " without an id: " + event.entityId()));
    }
}
