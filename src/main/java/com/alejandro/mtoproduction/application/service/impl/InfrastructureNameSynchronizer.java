package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository.Kind;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Guarda el nombre que trae el evento de un paquete o de una via. Lo comparten sus dos manejadores. */
@Component
@RequiredArgsConstructor
class InfrastructureNameSynchronizer {

    private static final Logger LOGGER = LoggerFactory.getLogger(InfrastructureNameSynchronizer.class);
    private static final int MAX_LENGTH = 255;

    private final InfrastructureNameRepository repository;

    void synchronize(Kind kind, IncomingEvent event, IncomingEventContext context) {
        long sourceId = MasterDataHandlers.sourceId(event);
        Optional<String> name = EventValues.text(event.values().get("name"));
        if (name.isEmpty()) {
            // Sin nombre no hay nada que guardar, y el que ya hubiera vale mas que un hueco.
            LOGGER.info("{} {} came without a name, nothing to keep", kind, sourceId);
            return;
        }
        boolean applied = repository.upsert(kind, sourceId, truncate(name.get()), context.sequenceNumber());
        LOGGER.info("Name of {} {} {}: sequenceNumber={}", kind, sourceId, applied ? "kept" : "discarded, a newer one is already there",
                context.sequenceNumber());
    }

    private static String truncate(String name) {
        return name.length() <= MAX_LENGTH ? name : name.substring(0, MAX_LENGTH);
    }
}
