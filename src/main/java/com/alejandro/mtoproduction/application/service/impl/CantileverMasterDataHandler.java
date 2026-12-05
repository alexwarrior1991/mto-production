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

import static com.alejandro.mtoproduction.application.service.impl.EventValues.code;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.id;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.number;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.object;

/**
 * Las mensulas de {@code mto-configuration}. Se siguen por su propio evento porque una mensula que cambia
 * <strong>no</strong> vuelve a publicar su perfil (README_MESSAGING.md §2.4 de alli): contarlas desde el
 * evento del perfil quedaria viejo. Cada una es un elemento sobre el que se mide su montaje.
 *
 * <p>Su via, su paquete, su kp y su orden son los de su perfil: los toma de el al llegar, y el perfil se los
 * propaga cuando cambia.</p>
 */
@Component
@RequiredArgsConstructor
class CantileverMasterDataHandler implements IncomingEventHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(CantileverMasterDataHandler.class);

    static final String CANTILEVER = "cantilever";

    private final WorkElementRepository repository;

    @Override
    public String sourceService() {
        return MasterDataRabbitMqNames.CONFIGURATION_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return CANTILEVER;
    }

    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        if (!MasterDataHandlers.isKnown(event)) {
            LOGGER.debug("Cantilever event {} ignored", event.eventName());
            return;
        }
        Map<String, Object> values = event.values();
        boolean deleted = MasterDataHandlers.isDeleted(event);
        Long id = id(values.get("id")).or(() -> id(event.entityId()))
                .orElseThrow(() -> new IllegalArgumentException("Cantilever event without an id: " + event.entityId()));

        Map<?, ?> profile = object(values.get("profile"));
        Long profileId = id(profile.get("id")).orElse(null);
        if (profileId == null && deleted) {
            // Un borrado cuyo perfil ya no existe llega con el a null.
            int written = repository.deactivate(WorkElementType.CANTILEVER.name(), id, context.sequenceNumber());
            LOGGER.info("Cantilever {} deleted at the source, without its profile: {}", id,
                    written == 1 ? "disabled" : "unknown or older than what is kept");
            return;
        }
        if (profileId == null) {
            throw new IllegalArgumentException("Cantilever " + id + " " + event.eventName() + " without its profile: " + values);
        }

        int written = repository.upsertCantilever(id, code(values.get("cantileverType")).orElseGet(() -> unnamed(id)), profileId,
                id(profile.get("trackId")).orElse(null), number(profile.get("kp")).orElse(null), !deleted, context.sequenceNumber());
        if (written == 0) {
            LOGGER.info("Cantilever {} {} with sequence {} is older than what is kept: ignored", id, event.eventName(),
                    context.sequenceNumber());
        }
    }

    /** El codigo de una mensula cuyo tipo aun no se sabe: la que solo se ha visto listada en su perfil. */
    static String unnamed(Long id) {
        return "#" + id;
    }
}
