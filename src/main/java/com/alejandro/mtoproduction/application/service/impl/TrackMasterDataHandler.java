package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.application.service.IncomingEventHandler;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.MasterDataRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository.Kind;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Las vias de {@code mto-configuration}: su nombre, que es como se dice en el panel, y su borrado, con el que todo lo de
 * la via deja de contar de una vez, sin esperar al {@code DELETED} de cada cosa, que llega detras y ya no cambia nada.
 * Su paquete llega con sus perfiles, que se republican cuando cambia.
 */
@Component
@RequiredArgsConstructor
class TrackMasterDataHandler implements IncomingEventHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(TrackMasterDataHandler.class);

    static final String TRACK = "track";

    private final WorkElementRepository repository;
    private final InfrastructureNameSynchronizer names;

    @Override
    public String sourceService() {
        return MasterDataRabbitMqNames.CONFIGURATION_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return TRACK;
    }

    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        if (MasterDataHandlers.isDeleted(event)) {
            long trackId = MasterDataHandlers.sourceId(event);
            int disabled = repository.deactivateByTrack(trackId, context.sequenceNumber());
            LOGGER.info("Track {} deleted at the source: {} elements disabled", trackId, disabled);
        } else if (MasterDataHandlers.isKnown(event)) {
            names.synchronize(Kind.TRACK, event, context);
        }
    }
}
