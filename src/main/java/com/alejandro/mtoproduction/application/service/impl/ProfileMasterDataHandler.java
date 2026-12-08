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

import java.math.BigDecimal;
import java.util.Map;
import java.util.List;
import java.util.Optional;

import static com.alejandro.mtoproduction.application.service.impl.EventValues.bool;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.code;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.codes;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.id;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.list;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.number;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.object;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.text;

/**
 * Los perfiles de {@code mto-configuration}: un poste en una via, con lo que decide que actividades le
 * aplican (si tiene cimentacion, anclaje y portico). Corre dentro de la transaccion del inbox y escribe solo
 * con los upserts nativos de {@link WorkElementRepository}, con la marca de la secuencia dentro de la
 * sentencia.
 *
 * <ul>
 *   <li>{@code created} y {@code updated}: el perfil tal como viene. Lo suyo (via, paquete, kp y orden) se
 *       propaga a sus mensulas, que su evento no republica, y las mensulas que lista se dan de alta: es lo
 *       que trae el republicado. El paquete de su via llega a los seccionadores y aisladores de esa via.</li>
 *   <li>{@code deleted}: desactivado. Deja de contar en el total; lo ya registrado sobre el no se borra.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
class ProfileMasterDataHandler implements IncomingEventHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProfileMasterDataHandler.class);

    static final String PROFILE = "profile";

    private final WorkElementRepository repository;

    @Override
    public String sourceService() {
        return MasterDataRabbitMqNames.CONFIGURATION_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return PROFILE;
    }

    /** Se une a la transaccion del inbox; llamado suelto, abre la suya. */
    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        if (!MasterDataHandlers.isKnown(event)) {
            LOGGER.debug("Profile event {} ignored", event.eventName());
            return;
        }
        Map<String, Object> values = event.values();
        Long sequenceNumber = context.sequenceNumber();
        boolean deleted = MasterDataHandlers.isDeleted(event);
        Long id = id(values.get("id")).or(() -> id(event.entityId()))
                .orElseThrow(() -> new IllegalArgumentException("Profile event without an id: " + event.entityId()));

        Optional<String> code = text(values.get("profileId"));
        Map<?, ?> track = object(values.get("track"));
        Optional<Long> trackId = id(track.get("id"));
        if (code.isEmpty() || trackId.isEmpty()) {
            if (deleted) {
                // Un borrado cuya via ya no existe llega con ella a null: basta con desactivarlo.
                int written = repository.deactivate(WorkElementType.PROFILE.name(), id, sequenceNumber);
                LOGGER.info("Profile {} deleted at the source, without its values: {}", id,
                        written == 1 ? "disabled" : "unknown or older than what is kept");
                return;
            }
            throw new IllegalArgumentException("Profile " + id + " " + event.eventName() + " without its profileId or its track: " + values);
        }

        Long executionPackageId = id(track.get("executionPackageId")).orElse(null);
        List<Long> stationIds = list(track.get("stationIds")).stream().map(EventValues::id).flatMap(Optional::stream).distinct().toList();
        Long stationId = stationIds.isEmpty() ? null : stationIds.getFirst();
        BigDecimal kp = number(values.get("kp")).orElse(null);
        Integer orderInTrack = number(values.get("orderInTrack")).map(BigDecimal::intValue).orElse(null);
        // Lo que pide «Macizo de anclaje» es el macizo, no cualquier anclaje: un seccionamiento (IO) o un anclaje de
        // retorno figuran entre los anclajes del perfil y no llevan macizo. Donde se ancla la catenaria lo dicen sus
        // codigos (WITH_TENSIONING).
        boolean hasAnchorage = values.get("anchorageFoundation") != null;
        // Un soporte de catenaria rigida (OCR, Overhead Conductor Rail) lo dice su tipo de soporte: no lleva poste ni
        // mensula que montar. Un evento sin el dato es un apoyo convencional.
        String supportType = code(values.get("supportType")).map(value -> EventValues.truncate(value, 100)).orElse(null);
        boolean rigid = isRigidSupport(supportType);
        // Una via desactivada no se construye: sus perfiles dejan de contar hasta que vuelva.
        boolean enabled = !deleted && bool(track.get("enabled")).orElse(true);

        int written = repository.upsertProfile(id, EventValues.truncate(code.get(), 150), trackId.get(), executionPackageId, stationId,
                kp, orderInTrack,
                values.get("foundation") != null, hasAnchorage, values.get("portal") != null,
                code(values.get("foundation")).orElse(null), code(values.get("poleType")).orElse(null),
                code(values.get("portal")).orElse(null), codes(values.get("anchorages")), codes(values.get("sectionings")),
                code(values.get("profileStatus")).orElse(null), rigid, supportType, enabled, sequenceNumber);
        if (written == 0) {
            LOGGER.info("Profile {} {} with sequence {} is older than what is kept: ignored", id, event.eventName(), sequenceNumber);
            return;
        }

        // Las estaciones de su via, todas: el mapa de una estacion ensena tambien la via que la tiene en segundo lugar.
        // Un evento sin la clave no dice nada de ellas; uno con la lista vacia dice que la via no pasa por ninguna.
        if (!deleted && track.containsKey("stationIds")) {
            String literal = stationIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",", "{", "}"));
            repository.removeOtherStationsOfTrack(trackId.get(), literal);
            repository.addStationsOfTrack(trackId.get(), literal);
        }
        repository.propagateProfileToCantilevers(id, trackId.get(), executionPackageId, stationId, kp, orderInTrack, rigid);
        repository.propagateProfileToDisconnectors(id, trackId.get(), kp, orderInTrack);
        if (executionPackageId != null) {
            repository.propagatePackageToTrack(trackId.get(), executionPackageId);
        }
        int cantilevers = 0;
        if (!deleted) {
            for (Object listed : list(values.get("cantilevers"))) {
                Optional<Long> cantileverId = id(object(listed).get("id"));
                if (cantileverId.isPresent()) {
                    cantilevers += repository.upsertCantileverOfProfile(cantileverId.get(), CantileverMasterDataHandler.unnamed(cantileverId.get()),
                            id, trackId.get(), executionPackageId, stationId, kp, orderInTrack, rigid, sequenceNumber);
                }
            }
        }
        LOGGER.debug("Profile {} {}: {} on track {}, enabled={}, {} cantilevers listed", id, event.eventName(), code.get(), trackId.get(),
                enabled, cantilevers);
    }

    /** Si un tipo de soporte es de catenaria rigida: {@code OCR SUPPORT} en el maestro de {@code mto-configuration}. */
    static boolean isRigidSupport(String supportTypeCode) {
        return supportTypeCode != null && supportTypeCode.trim().toUpperCase(java.util.Locale.ROOT).startsWith("OCR");
    }
}
