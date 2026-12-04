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

import static com.alejandro.mtoproduction.application.service.impl.EventValues.bool;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.id;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.number;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.object;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.text;

/**
 * Los aisladores de seccion de {@code mto-configuration}, con sus agujas, que viajan dentro: un aislador es
 * un elemento, no cada aguja. Su via y su kp son suyos; su paquete, el de su via.
 */
@Component
@RequiredArgsConstructor
class SectionInsulatorMasterDataHandler implements IncomingEventHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SectionInsulatorMasterDataHandler.class);

    static final String SECTION_INSULATOR = "section-insulator";

    private final WorkElementRepository repository;

    @Override
    public String sourceService() {
        return MasterDataRabbitMqNames.CONFIGURATION_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return SECTION_INSULATOR;
    }

    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        if (!MasterDataHandlers.isKnown(event)) {
            LOGGER.debug("Section insulator event {} ignored", event.eventName());
            return;
        }
        Map<String, Object> values = event.values();
        boolean deleted = MasterDataHandlers.isDeleted(event);
        Long id = id(values.get("id")).or(() -> id(event.entityId()))
                .orElseThrow(() -> new IllegalArgumentException("Section insulator event without an id: " + event.entityId()));

        Optional<String> name = text(values.get("name"));
        Optional<Long> trackId = id(object(values.get("track")).get("id"));
        if (name.isEmpty() || trackId.isEmpty()) {
            if (deleted) {
                repository.deactivate(WorkElementType.SECTION_INSULATOR.name(), id, context.sequenceNumber());
                return;
            }
            throw new IllegalArgumentException("Section insulator " + id + " " + event.eventName() + " without its name or its track: "
                    + values);
        }

        int written = repository.upsertSectionInsulator(id, EventValues.truncate(name.get(), 150), trackId.get(),
                id(object(values.get("station")).get("id")).orElse(null), number(values.get("kp")).orElse(null),
                !deleted && bool(values.get("enabled")).orElse(true), context.sequenceNumber());
        if (written == 0) {
            LOGGER.info("Section insulator {} {} with sequence {} is older than what is kept: ignored", id, event.eventName(),
                    context.sequenceNumber());
        }
    }
}
