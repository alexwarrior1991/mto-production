package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.application.service.IncomingEventHandler;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ResourcesSourceRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.FleetVehicleRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.alejandro.mtoproduction.application.service.impl.EventValues.bool;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.object;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.text;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.truncate;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.uuid;

/**
 * Los vehiculos de {@code mto-resources} ({@code mto.resources.vehicle.*}): la foto minima de la flota, lo
 * justo para saber que vehiculo existe y esta activo cuando un parte lo nombra. De su evento solo se leen su
 * codigo, su nombre, su modelo ({@code type.code}, {@code type.name}, {@code type.mobility}), si esta activo
 * y disponible y su estado; sus documentos y sus periodos de indisponibilidad no son de este servicio.
 *
 * <p>{@code deactivated} es el mismo upsert, inactivo. Lo que {@code mto-resources} republica
 * ({@code republished: true}) se aplica igual: es como se carga lo que ya existia.</p>
 */
@Component
@RequiredArgsConstructor
class ResourcesVehicleHandler implements IncomingEventHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ResourcesVehicleHandler.class);

    static final String VEHICLE = "vehicle";
    private static final String DEACTIVATED = "deactivated";

    private final FleetVehicleRepository repository;

    @Override
    public String sourceService() {
        return ResourcesSourceRabbitMqNames.RESOURCES_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return VEHICLE;
    }

    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        Map<String, Object> values = event.values();
        UUID id = uuid(event.entityId())
                .orElseThrow(() -> new IllegalArgumentException("Vehicle event without a valid id: " + event.entityId()));
        Long sequenceNumber = context.sequenceNumber();
        boolean deactivated = DEACTIVATED.equals(event.eventName());

        Optional<String> code = text(values.get("code"));
        if (code.isEmpty()) {
            if (deactivated) {
                repository.deactivateFromResources(id, sequenceNumber);
                return;
            }
            throw new IllegalArgumentException("Vehicle " + id + " " + event.eventName() + " without its code: " + values);
        }

        Map<?, ?> type = object(values.get("type"));
        boolean active = !deactivated && bool(values.get("active")).orElse(true);
        int written = repository.upsertFromResources(id, truncate(code.get(), 32), truncate(text(values.get("name")).orElse(null), 150),
                truncate(text(type.get("code")).orElse(null), 32), truncate(text(type.get("name")).orElse(null), 150),
                truncate(text(type.get("mobility")).orElse(null), 32), active, active ? bool(values.get("available")).orElse(null) : Boolean.FALSE,
                truncate(text(values.get("operationalStatus")).orElse(null), 32), sequenceNumber);
        if (written == 0) {
            LOGGER.info("Vehicle {} {} with sequence {} is older than what is kept: ignored", id, event.eventName(), sequenceNumber);
        } else {
            LOGGER.debug("Vehicle {} {}: {}, active={}", id, event.eventName(), code.get(), active);
        }
    }
}
