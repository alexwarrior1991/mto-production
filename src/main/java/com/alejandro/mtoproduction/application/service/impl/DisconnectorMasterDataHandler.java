package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.application.service.IncomingEventHandler;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.MasterDataRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;

import static com.alejandro.mtoproduction.application.service.impl.EventValues.id;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.number;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.object;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.text;

/**
 * Los seccionadores de {@code mto-configuration}. Uno en un poste toma su via y su kp del poste salvo que
 * traiga los suyos (en un haz de vias cuelga a veces del poste de una y maniobra otra); uno sin poste trae
 * su via y su kp. Su paquete es el de su via, que dicen los perfiles: su evento no lo trae.
 */
@Component
@RequiredArgsConstructor
class DisconnectorMasterDataHandler implements IncomingEventHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(DisconnectorMasterDataHandler.class);

    static final String DISCONNECTOR = "disconnector";

    private final WorkElementRepository repository;

    @Override
    public String sourceService() {
        return MasterDataRabbitMqNames.CONFIGURATION_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return DISCONNECTOR;
    }

    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        if (!MasterDataHandlers.isKnown(event)) {
            LOGGER.debug("Disconnector event {} ignored", event.eventName());
            return;
        }
        Map<String, Object> values = event.values();
        boolean deleted = MasterDataHandlers.isDeleted(event);
        Long id = id(values.get("id")).or(() -> id(event.entityId()))
                .orElseThrow(() -> new IllegalArgumentException("Disconnector event without an id: " + event.entityId()));

        Optional<String> name = text(values.get("name"));
        if (name.isEmpty()) {
            if (deleted) {
                repository.deactivate(WorkElementType.DISCONNECTOR.name(), id, context.sequenceNumber());
                return;
            }
            throw new IllegalArgumentException("Disconnector " + id + " " + event.eventName() + " without its name: " + values);
        }

        int written = repository.upsertDisconnector(id, EventValues.truncate(name.get(), 150),
                id(object(values.get("profile")).get("id")).orElse(null),
                id(object(values.get("track")).get("id")).orElse(null),
                id(object(values.get("station")).get("id")).orElse(null),
                number(values.get("kp")).orElse(null), !deleted, context.sequenceNumber());
        if (written == 0) {
            LOGGER.info("Disconnector {} {} with sequence {} is older than what is kept: ignored", id, event.eventName(),
                    context.sequenceNumber());
        }
    }
}
