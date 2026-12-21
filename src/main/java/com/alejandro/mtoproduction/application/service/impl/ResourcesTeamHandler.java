package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.application.service.IncomingEventHandler;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ResourcesSourceRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.TeamPerson;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.TeamVehicle;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProductionTeamRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.alejandro.mtoproduction.application.service.impl.EventValues.bool;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.list;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.object;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.text;
import static com.alejandro.mtoproduction.application.service.impl.EventValues.uuid;

/**
 * Los equipos de {@code mto-resources} ({@code mto.resources.team.*}). Se guardan <strong>solo los de
 * disciplina {@code CONSTRUCTION}</strong>, el espejo de {@code mto-maintenance}, que guarda solo los de
 * mantenimiento: con su jefe, su supervisor, su jefe de supervisores, sus linemen, sus vehiculos y sus paquetes.
 *
 * <ul>
 *   <li>{@code created} y {@code updated} de un equipo de construccion: el equipo tal como viene.</li>
 *   <li>{@code deactivated}: el mismo upsert, inactivo.</li>
 *   <li>Un equipo de otra disciplina: se ignora; si se conocia (cambio de disciplina), se desactiva.</li>
 * </ul>
 *
 * <p>Lo que {@code mto-resources} republica ({@code republished: true}) se aplica igual: es como se carga
 * lo que ya existia.</p>
 */
@Component
@RequiredArgsConstructor
class ResourcesTeamHandler implements IncomingEventHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ResourcesTeamHandler.class);

    static final String TEAM = "team";
    static final String CONSTRUCTION = "CONSTRUCTION";
    private static final String DEACTIVATED = "deactivated";

    private final ProductionTeamRepository repository;
    private final JsonMapper jsonMapper;

    @Override
    public String sourceService() {
        return ResourcesSourceRabbitMqNames.RESOURCES_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return TEAM;
    }

    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        Map<String, Object> values = event.values();
        UUID id = uuid(event.entityId())
                .orElseThrow(() -> new IllegalArgumentException("Team event without a valid id: " + event.entityId()));
        Long sequenceNumber = context.sequenceNumber();

        Optional<String> discipline = text(values.get("discipline"));
        if (discipline.isPresent() && !CONSTRUCTION.equals(discipline.get())) {
            int written = repository.deactivateFromResources(id, sequenceNumber);
            LOGGER.debug("Team {} of discipline {} ignored{}", id, discipline.get(), written == 1 ? ": it was known, now inactive" : "");
            return;
        }

        Optional<String> code = text(values.get("code"));
        Optional<String> name = text(values.get("name"));
        if (discipline.isEmpty() || code.isEmpty() || name.isEmpty()) {
            if (DEACTIVATED.equals(event.eventName())) {
                repository.deactivateFromResources(id, sequenceNumber);
                return;
            }
            throw new IllegalArgumentException("Team " + id + " " + event.eventName() + " without its discipline, code or name: " + values);
        }

        TeamPerson leader = person(values.get("leader"));
        TeamPerson supervisor = person(values.get("supervisor"));
        TeamPerson chiefSupervisor = person(values.get("chiefSupervisor"));
        List<TeamPerson> members = new ArrayList<>();
        for (Object member : list(values.get("members"))) {
            TeamPerson person = person(member);
            if (person != null) {
                members.add(person);
            }
        }
        Set<String> usernames = new LinkedHashSet<>();
        for (TeamPerson person : members) {
            addUsername(usernames, person);
        }
        addUsername(usernames, leader);
        addUsername(usernames, supervisor);
        addUsername(usernames, chiefSupervisor);

        boolean active = !DEACTIVATED.equals(event.eventName()) && bool(values.get("active")).orElse(true);
        String executionPackageIds = list(values.get("executionPackageIds")).stream()
                .map(EventValues::id)
                .flatMap(Optional::stream)
                .map(String::valueOf)
                .collect(Collectors.joining(",", "{", "}"));

        Map<?, ?> defaultVehicle = object(values.get("defaultVehicle"));
        int written = repository.upsertFromResources(id, EventValues.truncate(code.get(), 32), EventValues.truncate(name.get(), 150), active,
                executionPackageIds, json(leader), json(supervisor), json(chiefSupervisor), jsonMapper.writeValueAsString(members),
                arrayLiteral(usernames), text(defaultVehicle.get("code")).orElse(null),
                jsonMapper.writeValueAsString(vehicles(values, defaultVehicle)), sequenceNumber);
        if (written == 0) {
            LOGGER.info("Team {} {} with sequence {} is older than what is kept: ignored", id, event.eventName(), sequenceNumber);
        } else {
            LOGGER.debug("Team {} {}: {} with {} linemen, active={}", id, event.eventName(), code.get(), members.size(), active);
        }
    }

    /** Una persona del evento; nula si no viene o no trae su id. */
    private static TeamPerson person(Object value) {
        Map<?, ?> person = object(value);
        return uuid(person.get("personId"))
                .map(personId -> new TeamPerson(personId, text(person.get("code")).orElse(null), text(person.get("fullName")).orElse(null),
                        text(person.get("username")).orElse(null), text(person.get("category")).orElse(null),
                        text(person.get("userId")).orElse(null)))
                .orElse(null);
    }

    /**
     * Los vehiculos del equipo, sin repetir ninguno. Un evento sin la clave {@code vehicles} (un emisor
     * anterior) dice solo su {@code defaultVehicle}: ese es entonces su unico vehiculo, el principal.
     */
    private static List<TeamVehicle> vehicles(Map<String, Object> values, Map<?, ?> defaultVehicle) {
        List<TeamVehicle> vehicles = new ArrayList<>();
        if (!values.containsKey("vehicles")) {
            uuid(defaultVehicle.get("id")).ifPresent(vehicleId -> vehicles.add(
                    new TeamVehicle(vehicleId, text(defaultVehicle.get("code")).orElse(null), true)));
            return vehicles;
        }
        Set<UUID> seen = new LinkedHashSet<>();
        for (Object item : list(values.get("vehicles"))) {
            Map<?, ?> vehicle = object(item);
            uuid(vehicle.get("id")).filter(seen::add).ifPresent(vehicleId -> vehicles.add(
                    new TeamVehicle(vehicleId, text(vehicle.get("code")).orElse(null), bool(vehicle.get("main")).orElse(false))));
        }
        return vehicles;
    }

    private String json(TeamPerson person) {
        return person == null ? null : jsonMapper.writeValueAsString(person);
    }

    private static void addUsername(Set<String> usernames, TeamPerson person) {
        if (person != null && person.username() != null) {
            usernames.add(person.username().toLowerCase(Locale.ROOT));
        }
    }

    /** Un literal de array de PostgreSQL, {@code {"a","b"}}, con cada elemento entre comillas y escapado. */
    static String arrayLiteral(Set<String> elements) {
        return elements.stream()
                .map(element -> "\"" + element.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "{", "}"));
    }
}
