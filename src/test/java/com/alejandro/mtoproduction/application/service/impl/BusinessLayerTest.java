package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.activity.ActivityResponse;
import com.alejandro.mtoproduction.application.dto.activity.ActivityUpdateRequest;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.messaging.DomainEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventMessage;
import com.alejandro.mtoproduction.application.dto.messaging.MasterDataChangedMessage;
import com.alejandro.mtoproduction.application.dto.team.TeamResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunProposal;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunUpdateRequest;
import com.alejandro.mtoproduction.application.exception.DuplicateCodeException;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.StaleVersionException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.service.ActivityService;
import com.alejandro.mtoproduction.application.service.DomainEventPublisher;
import com.alejandro.mtoproduction.application.service.IncomingEventHandler;
import com.alejandro.mtoproduction.application.service.TeamService;
import com.alejandro.mtoproduction.application.service.WireRunService;
import com.alejandro.mtoproduction.application.service.WorkElementService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProductionTeam;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkApplicability;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProductionTeamRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import com.alejandro.mtoproduction.support.PostgreSQLTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Los servicios y los manejadores contra un PostgreSQL real, con el contexto entero y un
 * {@link RecordingEventPublisher}. Aqui no se simulan los repositorios a proposito, como en
 * {@code mto-resources}: las reglas de este servicio son reglas de filas (la marca de la secuencia dentro de
 * la sentencia, los indices unicos, lo que un perfil propaga a sus mensulas), y un doble las daria por
 * buenas sin probarlas. La base se comparte entre casos y entre ejecuciones: cada uno crea lo suyo con ids
 * aleatorios.
 */
@ActiveProfiles("test")
@SpringBootTest
class BusinessLayerTest extends PostgreSQLTestContainer {

    private static final String CONFIGURATION = "mto-configuration";
    private static final String RESOURCES = "mto-resources";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registerPostgreSQLProperties(registry);
    }

    @TestConfiguration
    static class Probes {
        @Bean
        @Primary
        RecordingEventPublisher recordingEventPublisher() {
            return new RecordingEventPublisher();
        }
    }

    private final JsonMapper json = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    @Autowired
    private List<IncomingEventHandler> handlers;
    @Autowired
    private WorkElementRepository elements;
    @Autowired
    private ProductionTeamRepository teamRows;
    @Autowired
    private WorkElementService elementService;
    @Autowired
    private TeamService teams;
    @Autowired
    private ActivityService activities;
    @Autowired
    private WireRunService wireRuns;

    // ------------------------------------------------------------------------------------------------
    // Lo que hay que construir: los datos maestros de mto-configuration
    // ------------------------------------------------------------------------------------------------

    /**
     * El ejemplo que versiona mto-configuration, por el manejador real hasta la fila: el perfil con su via, su
     * paquete y su kp, y las mensulas que lista dadas de alta colgando de el.
     */
    @Test
    void theProfileExampleOfConfigurationBecomesAnElementWithTheCantileversItLists() throws IOException {
        IncomingEvent event = masterDataExample("profile");

        handle(CONFIGURATION, event, null);

        WorkElement profile = element(WorkElementType.PROFILE, 6802L);
        assertEquals("68-2.05", profile.getCode());
        assertEquals(52L, profile.getTrackId());
        assertEquals(5L, profile.getExecutionPackageId());
        assertEquals(51L, profile.getStationId());
        assertEquals(0, new BigDecimal("68205").compareTo(profile.getKp()));
        assertEquals(5, profile.getOrderInTrack());
        assertEquals("HEB", profile.getPoleTypeCode());
        assertEquals("NS", profile.getSectioningCodes());
        assertFalse(profile.isHasFoundation(), "The example has no foundation");
        assertTrue(profile.isEnabled());

        List<?> listed = (List<?>) event.values().get("cantilevers");
        assertFalse(listed.isEmpty(), "The example lists its cantilevers");
        for (Object cantilever : listed) {
            long id = ((Number) ((Map<?, ?>) cantilever).get("id")).longValue();
            WorkElement row = element(WorkElementType.CANTILEVER, id);
            assertEquals(6802L, row.getParentSourceId());
            assertEquals(52L, row.getTrackId());
            assertEquals(5L, row.getExecutionPackageId());
            assertEquals(5, row.getOrderInTrack());
        }
    }

    /** Los otros tres ejemplos con manejador: cada uno deja su fila con lo que este servicio lee. */
    @Test
    void theCantileverDisconnectorAndInsulatorExamplesBecomeElements() throws IOException {
        handle(CONFIGURATION, masterDataExample("profile"), null);
        IncomingEvent cantilever = masterDataExample("cantilever");
        IncomingEvent disconnector = masterDataExample("disconnector");
        IncomingEvent insulator = masterDataExample("section-insulator");

        handle(CONFIGURATION, cantilever, null);
        handle(CONFIGURATION, disconnector, null);
        handle(CONFIGURATION, insulator, null);

        WorkElement cantileverRow = element(WorkElementType.CANTILEVER, id(cantilever));
        assertEquals(((Map<?, ?>) cantilever.values().get("cantileverType")).get("code"), cantileverRow.getCode());
        assertNotNull(cantileverRow.getParentSourceId());
        WorkElement disconnectorRow = element(WorkElementType.DISCONNECTOR, id(disconnector));
        assertEquals(disconnector.values().get("name"), disconnectorRow.getCode());
        WorkElement insulatorRow = element(WorkElementType.SECTION_INSULATOR, id(insulator));
        assertEquals(insulator.values().get("name"), insulatorRow.getCode());
        assertNotNull(insulatorRow.getTrackId());
    }

    @Test
    void whatAProfileHasDecidesTheActivitiesThatApplyToIt() {
        long track = randomId();
        long bare = randomId();
        long full = randomId();
        handle(CONFIGURATION, profile(bare, "P-BARE", track, 9L, "100", 1, Map.of()), 1L);
        Map<String, Object> extras = new HashMap<>();
        extras.put("foundation", Map.of("id", 1, "code", "M2"));
        extras.put("anchorageFoundation", Map.of("id", 2, "code", "AnM1"));
        extras.put("anchorages", List.of(Map.of("id", 3, "code", "CP+AnMC"), Map.of("id", 4, "code", "AnFW")));
        extras.put("portal", Map.of("id", 5, "code", "PR-12"));
        handle(CONFIGURATION, profile(full, "P-FULL", track, 9L, "160", 2, extras), 2L);

        WorkElement bareRow = element(WorkElementType.PROFILE, bare);
        assertTrue(bareRow.admits(WorkApplicability.ALL));
        assertFalse(bareRow.admits(WorkApplicability.WITH_FOUNDATION));
        assertFalse(bareRow.admits(WorkApplicability.WITH_ANCHORAGE));
        assertFalse(bareRow.admits(WorkApplicability.WITH_PORTAL));
        WorkElement fullRow = element(WorkElementType.PROFILE, full);
        assertTrue(fullRow.admits(WorkApplicability.WITH_FOUNDATION));
        assertTrue(fullRow.admits(WorkApplicability.WITH_ANCHORAGE));
        assertTrue(fullRow.admits(WorkApplicability.WITH_PORTAL));
        assertEquals("M2", fullRow.getFoundationCode());
        assertEquals("PR-12", fullRow.getPortalCode());
        assertEquals("CP+AnMC,AnFW", fullRow.getAnchorageCodes());
    }

    /** La marca de la secuencia vive dentro de la sentencia: un evento anterior a lo guardado no cambia nada. */
    @Test
    void anEventOlderThanWhatIsKeptChangesNothingAndARedeliveryIsHarmless() {
        long track = randomId();
        long id = randomId();
        handle(CONFIGURATION, profile(id, "NEW", track, 9L, "100", 1, Map.of()), 20L);

        handle(CONFIGURATION, profile(id, "OLD", track, 9L, "50", 1, Map.of()), 10L);
        assertEquals("NEW", element(WorkElementType.PROFILE, id).getCode(), "An older event is ignored");

        handle(CONFIGURATION, profile(id, "NEW", track, 9L, "100", 1, Map.of()), 20L);
        assertEquals("NEW", element(WorkElementType.PROFILE, id).getCode(), "A redelivery writes the same");

        handle(CONFIGURATION, profile(id, "NEWER", track, 9L, "100", 1, Map.of()), null);
        WorkElement row = element(WorkElementType.PROFILE, id);
        assertEquals("NEWER", row.getCode(), "Without a sequence it applies");
        assertEquals(20L, row.getSourceSequenceNumber(), "And keeps the stored watermark");
    }

    /**
     * Una mensula no trae el paquete ni el orden, y no se republica cuando su perfil cambia de via: los toma
     * de su perfil al llegar, y el perfil se los propaga cuando cambia.
     */
    @Test
    void aCantileverTakesWhatIsOfItsProfileAndFollowsItWhenItMoves() {
        long track = randomId();
        long otherTrack = randomId();
        long profileId = randomId();
        long early = randomId();
        long late = randomId();

        // Llega antes que su perfil: solo sabe lo que trae su evento.
        handle(CONFIGURATION, cantilever(early, "C1", profileId, track, "300", "updated"), 1L);
        WorkElement orphan = element(WorkElementType.CANTILEVER, early);
        assertEquals(track, orphan.getTrackId());
        assertNull(orphan.getExecutionPackageId(), "Its event does not say the package");

        handle(CONFIGURATION, profile(profileId, "P-1", track, 14L, "300", 7, Map.of()), 2L);
        WorkElement adopted = element(WorkElementType.CANTILEVER, early);
        assertEquals(14L, adopted.getExecutionPackageId(), "Its profile gives it the package");
        assertEquals(7, adopted.getOrderInTrack());

        handle(CONFIGURATION, cantilever(late, "C2", profileId, track, "300", "created"), 3L);
        WorkElement born = element(WorkElementType.CANTILEVER, late);
        assertEquals("C2", born.getCode());
        assertEquals(14L, born.getExecutionPackageId(), "Born with what is of its profile");
        assertEquals(7, born.getOrderInTrack());

        handle(CONFIGURATION, profile(profileId, "P-1", otherTrack, 15L, "410", 2, Map.of()), 4L);
        for (long id : List.of(early, late)) {
            WorkElement moved = element(WorkElementType.CANTILEVER, id);
            assertEquals(otherTrack, moved.getTrackId());
            assertEquals(15L, moved.getExecutionPackageId());
            assertEquals(0, new BigDecimal("410").compareTo(moved.getKp()));
            assertEquals(2, moved.getOrderInTrack());
        }
        assertEquals("C1", element(WorkElementType.CANTILEVER, early).getCode(), "The profile does not rename it");
    }

    /** El evento del perfil da de alta las mensulas que lista sin pisar el codigo que ya dijo su propio evento. */
    @Test
    void aCantileverListedInItsProfileKeepsTheCodeItsOwnEventGaveIt() {
        long track = randomId();
        long profileId = randomId();
        long named = randomId();
        long listedOnly = randomId();
        handle(CONFIGURATION, cantilever(named, "C7", profileId, track, "10", "created"), 1L);

        Map<String, Object> extras = Map.of("cantilevers", List.of(Map.of("id", named), Map.of("id", listedOnly)));
        handle(CONFIGURATION, profile(profileId, "P-9", track, 3L, "10", 1, extras), 2L);

        assertEquals("C7", element(WorkElementType.CANTILEVER, named).getCode());
        WorkElement unnamed = element(WorkElementType.CANTILEVER, listedOnly);
        assertEquals("#" + listedOnly, unnamed.getCode(), "Nobody has said its type yet");
        assertEquals(profileId, unnamed.getParentSourceId());
        assertEquals(3L, unnamed.getExecutionPackageId());
    }

    /**
     * Un seccionador en un poste toma su via y su kp del poste; uno sin poste trae los suyos. Ninguno trae su
     * paquete: es el de su via, que dicen los perfiles, tambien cuando la via pasa a otro.
     */
    @Test
    void aDisconnectorAndAnInsulatorTakeThePackageOfTheirTrack() {
        long track = randomId();
        long profileId = randomId();
        long onPole = randomId();
        long alone = randomId();
        long insulator = randomId();
        handle(CONFIGURATION, profile(profileId, "P-5", track, 21L, "900", 4, Map.of()), 1L);

        handle(CONFIGURATION, event("disconnector", onPole, "updated", Map.of("id", onPole, "name", "S-12",
                "profile", Map.of("id", profileId), "station", Map.of("id", 8))), 2L);
        handle(CONFIGURATION, event("disconnector", alone, "updated", Map.of("id", alone, "name", "S-13", "kp", 955.5,
                "track", Map.of("id", track))), 3L);
        handle(CONFIGURATION, event("section-insulator", insulator, "updated", Map.of("id", insulator, "name", "SI-3", "kp", 960,
                "enabled", true, "track", Map.of("id", track))), 4L);

        WorkElement pole = element(WorkElementType.DISCONNECTOR, onPole);
        assertEquals(track, pole.getTrackId());
        assertEquals(0, new BigDecimal("900").compareTo(pole.getKp()));
        assertEquals(21L, pole.getExecutionPackageId());
        assertEquals(8L, pole.getStationId());
        assertEquals(profileId, pole.getParentSourceId());
        WorkElement free = element(WorkElementType.DISCONNECTOR, alone);
        assertEquals(0, new BigDecimal("955.5").compareTo(free.getKp()));
        assertEquals(21L, free.getExecutionPackageId());
        assertEquals(21L, element(WorkElementType.SECTION_INSULATOR, insulator).getExecutionPackageId());

        // La via pasa a otro paquete: mto-configuration republica sus perfiles, no sus seccionadores.
        handle(CONFIGURATION, profile(profileId, "P-5", track, 22L, "900", 4, Map.of()), 5L);
        assertEquals(22L, element(WorkElementType.DISCONNECTOR, alone).getExecutionPackageId());
        assertEquals(22L, element(WorkElementType.SECTION_INSULATOR, insulator).getExecutionPackageId());
    }

    /** Borrar en el origen desactiva: deja de contar, pero la fila sigue, con lo que se haya registrado sobre ella. */
    @Test
    void aDeletedProfileIsDisabledAndALateEventDoesNotBringItBack() {
        long track = randomId();
        long id = randomId();
        handle(CONFIGURATION, profile(id, "P-DEL", track, 9L, "100", 1, Map.of()), 10L);

        IncomingEvent deleted = new IncomingEvent("profile", String.valueOf(id), "deleted", profileValues(id, "P-DEL", track, 9L, "100", 1, Map.of()));
        handle(CONFIGURATION, deleted, 12L);
        assertFalse(element(WorkElementType.PROFILE, id).isEnabled());

        handle(CONFIGURATION, profile(id, "P-DEL", track, 9L, "100", 1, Map.of()), 11L);
        assertFalse(element(WorkElementType.PROFILE, id).isEnabled(), "An update older than the deletion does not resurrect it");

        // Un borrado cuya via ya no existe llega sin ella: basta con el id.
        long orphan = randomId();
        handle(CONFIGURATION, profile(orphan, "P-ORPHAN", track, 9L, "120", 2, Map.of()), 13L);
        Map<String, Object> bare = new HashMap<>();
        bare.put("id", orphan);
        bare.put("track", null);
        handle(CONFIGURATION, new IncomingEvent("profile", String.valueOf(orphan), "deleted", bare), 14L);
        assertFalse(element(WorkElementType.PROFILE, orphan).isEnabled());
    }

    @Test
    void aDeletedTrackDisablesEverythingOnItAtOnce() {
        long track = randomId();
        long other = randomId();
        long profileId = randomId();
        long cantileverId = randomId();
        long insulator = randomId();
        long elsewhere = randomId();
        handle(CONFIGURATION, profile(profileId, "P-T", track, 9L, "100", 1, Map.of("cantilevers", List.of(Map.of("id", cantileverId)))), 1L);
        handle(CONFIGURATION, event("section-insulator", insulator, "created", Map.of("id", insulator, "name", "SI-T", "track", Map.of("id", track))), 2L);
        handle(CONFIGURATION, profile(elsewhere, "P-O", other, 9L, "100", 1, Map.of()), 3L);

        handle(CONFIGURATION, event("track", track, "updated", Map.of("id", track, "name", "renamed")), 4L);
        assertTrue(element(WorkElementType.PROFILE, profileId).isEnabled(), "Only its deletion says something here");

        handle(CONFIGURATION, event("track", track, "deleted", Map.of("id", track)), 5L);

        assertFalse(element(WorkElementType.PROFILE, profileId).isEnabled());
        assertFalse(element(WorkElementType.CANTILEVER, cantileverId).isEnabled());
        assertFalse(element(WorkElementType.SECTION_INSULATOR, insulator).isEnabled());
        assertTrue(element(WorkElementType.PROFILE, elsewhere).isEnabled(), "Another track is untouched");
        assertEquals(5L, element(WorkElementType.PROFILE, profileId).getSourceSequenceNumber(), "The watermark advances with it");
    }

    @Test
    void aProfileEventWithoutWhatNeverLacksFailsSoThatItEndsInTheDeadLetterQueue() {
        long id = randomId();
        Map<String, Object> values = new HashMap<>();
        values.put("id", id);
        values.put("profileId", "P-BAD");
        assertThrows(IllegalArgumentException.class,
                () -> handle(CONFIGURATION, new IncomingEvent("profile", String.valueOf(id), "updated", values), 1L));
        assertTrue(elements.findByTypeAndSourceEntityId(WorkElementType.PROFILE, id).isEmpty());
    }

    @Test
    void theElementsOfATrackAreListedInTheirPhysicalOrder() {
        long track = randomId();
        long third = randomId();
        long first = randomId();
        long second = randomId();
        handle(CONFIGURATION, profile(third, "P-3", track, 9L, "100", 3, Map.of()), 1L);
        handle(CONFIGURATION, profile(first, "P-1", track, 9L, "300", 1, Map.of()), 2L);
        handle(CONFIGURATION, profile(second, "P-2", track, 9L, "200", 2, Map.of()), 3L);

        List<String> codes = elementService.search(null, WorkElementType.PROFILE, track, null, true,
                        PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("orderInTrack", "kp", "id")))
                .content().stream().map(element -> element.code()).toList();

        assertEquals(List.of("P-1", "P-2", "P-3"), codes);
        assertEquals(1, elementService.search("p-2", null, track, null, null, PageRequest.of(0, 10)).content().size());
    }

    // ------------------------------------------------------------------------------------------------
    // Quien construye: los equipos de mto-resources
    // ------------------------------------------------------------------------------------------------

    /** El ejemplo que versiona mto-resources es de un equipo de mantenimiento: aqui no se guarda. */
    @Test
    void theTeamExampleOfResourcesIsOfMaintenanceAndIsNotKept() throws IOException {
        IncomingEvent event = teamExample("updated");
        assertEquals("MAINTENANCE", event.values().get("discipline"));

        handle(RESOURCES, event, null);

        assertTrue(teamRows.findById(UUID.fromString(event.entityId())).isEmpty());
    }

    /** El mismo ejemplo, de construccion: el equipo con su jefe, sus linemen, sus paquetes y quien figura en el. */
    @Test
    void aConstructionTeamIsKeptWithItsCrewItsPackagesAndItsUsernames() throws IOException {
        IncomingEvent example = teamExample("updated");
        UUID id = UUID.randomUUID();
        Map<String, Object> values = new HashMap<>(example.values());
        values.put("discipline", "CONSTRUCTION");
        values.put("code", "CT-" + id.toString().substring(0, 8));

        handle(RESOURCES, new IncomingEvent("team", id.toString(), "created", values), 7L);

        TeamResponse team = teams.findById(id);
        assertEquals(values.get("code"), team.code());
        assertTrue(team.active());
        assertEquals(List.of(4L, 5L, 6L), team.executionPackageIds());
        assertEquals("Yossi Cohen", team.leader().fullName());
        assertEquals("equipo.supervisor", team.supervisor().username());
        assertEquals("CHIEF_SUPERVISOR", team.chiefSupervisor().category());
        assertEquals(4, team.members().size());
        assertEquals(5, team.crew().size(), "The leader and the four linemen");
        assertEquals("RR-07", team.defaultVehicleCode());

        ProductionTeam row = teamRows.findById(id).orElseThrow();
        assertEquals(Set.of("equipo.jefe", "equipo.supervisor", "equipo.jefe-supervisores", "equipo.operario"), Set.copyOf(row.getUsernames()));
        assertTrue(row.worksIn(5L));
        assertFalse(row.worksIn(9L));
        assertTrue(teamRows.findActiveByUsername("equipo.operario").stream().anyMatch(found -> found.getId().equals(id)));
        assertTrue(teams.findAll(true, 5L).stream().anyMatch(found -> found.id().equals(id)));
        assertTrue(teams.findAll(true, 9L).stream().noneMatch(found -> found.id().equals(id)));
    }

    @Test
    void aTeamThatIsDeactivatedOrLeavesConstructionStopsBeingActive() throws IOException {
        Map<String, Object> values = new HashMap<>(teamExample("updated").values());
        values.put("discipline", "CONSTRUCTION");
        UUID deactivated = UUID.randomUUID();
        UUID moved = UUID.randomUUID();
        handle(RESOURCES, new IncomingEvent("team", deactivated.toString(), "created", values), 1L);
        handle(RESOURCES, new IncomingEvent("team", moved.toString(), "created", values), 2L);

        handle(RESOURCES, new IncomingEvent("team", deactivated.toString(), "deactivated", values), 3L);
        assertFalse(teams.findById(deactivated).active());

        Map<String, Object> maintenance = new HashMap<>(values);
        maintenance.put("discipline", "MAINTENANCE");
        handle(RESOURCES, new IncomingEvent("team", moved.toString(), "updated", maintenance), 4L);
        assertFalse(teams.findById(moved).active(), "It was known here: now it is not a construction team");

        handle(RESOURCES, new IncomingEvent("team", moved.toString(), "updated", values), 3L);
        assertFalse(teams.findById(moved).active(), "An older event does not bring it back");
        assertThrows(NotFoundException.class, () -> teams.findById(UUID.randomUUID()));
    }

    // ------------------------------------------------------------------------------------------------
    // El catalogo de actividades
    // ------------------------------------------------------------------------------------------------

    @Test
    void theCatalogueIsSeededInTheOrderOfTheWorks() {
        List<ActivityResponse> catalogue = activities.findAll();

        List<String> codes = catalogue.stream().map(ActivityResponse::code).toList();
        assertTrue(codes.containsAll(List.of("SETTING_OUT", "FOUNDATION_EXCAVATION", "FOUNDATION_CONCRETE", "ANCHOR_FOUNDATION",
                "POLE_ERECTION", "PORTAL", "POLE_DRESSING", "CANTILEVER_ASSEMBLY", "FEEDER_STRINGING", "MESSENGER_STRINGING",
                "CONTACT_WIRE_STRINGING", "DROPPERS", "ADJUSTMENT", "DISCONNECTORS", "SECTION_INSULATORS", "EARTHING", "FINAL_CHECK")));
        assertEquals(17, catalogue.size());

        ActivityResponse concrete = activities.findByCode("foundation_concrete");
        assertEquals(WorkScope.PROFILE, concrete.scope());
        assertEquals(WorkApplicability.WITH_FOUNDATION, concrete.applicability());
        assertEquals(WorkUnit.UNIT, concrete.unit());
        ActivityResponse stringing = activities.findByCode("CONTACT_WIRE_STRINGING");
        assertEquals(WorkScope.WIRE_RUN, stringing.scope());
        assertEquals(WorkUnit.METRE, stringing.unit());
        assertEquals(WorkScope.CANTILEVER, activities.findByCode("CANTILEVER_ASSEMBLY").scope());
        assertThrows(NotFoundException.class, () -> activities.findByCode("NO_SUCH_ACTIVITY"));
    }

    @Test
    void anActivityChangesItsNameOrderWeightAndWhetherItIsActiveWithTheVersionRead() {
        ActivityResponse read = activities.findByCode("EARTHING");

        ActivityResponse changed = activities.patch("EARTHING", MergePatch.of(new ActivityUpdateRequest(null, null, new BigDecimal("1.50"),
                null, read.version())));

        assertEquals(0, new BigDecimal("1.50").compareTo(changed.weight()));
        assertEquals(read.name(), changed.name(), "What does not travel is not touched");
        assertEquals(read.version() + 1, changed.version());
        assertThrows(StaleVersionException.class, () -> activities.patch("EARTHING",
                MergePatch.of(new ActivityUpdateRequest("Otro nombre", null, null, null, read.version()))));
        assertThrows(ValidationException.class, () -> activities.patch("EARTHING",
                new MergePatch<>(new ActivityUpdateRequest(null, null, null, null, changed.version()), Set.of("name"))));
        assertFalse(activities.findRevisions("EARTHING", PageRequest.of(0, 5)).content().isEmpty(), "Its change left a revision");

        activities.patch("EARTHING", MergePatch.of(new ActivityUpdateRequest(null, null, read.weight(), null, changed.version())));
    }

    // ------------------------------------------------------------------------------------------------
    // Los cantones
    // ------------------------------------------------------------------------------------------------

    @Test
    void aWireRunIsOfATrackAndItsLengthIsTheDistanceBetweenItsKpUnlessSaid() {
        long track = randomId();
        handle(CONFIGURATION, profile(randomId(), "P-W", track, 31L, "1000", 1, Map.of()), 1L);

        WireRunResponse byKp = wireRuns.create(new WireRunRequest(" c-01 ", track, new BigDecimal("1000"), new BigDecimal("2225.5"), null, " "));
        WireRunResponse said = wireRuns.create(new WireRunRequest("C-02", track, new BigDecimal("2225.5"), new BigDecimal("3400"),
                new BigDecimal("1180.250"), "Sobre el viaducto"));

        assertEquals("C-01", byKp.code());
        assertEquals(0, new BigDecimal("1225.5").compareTo(byKp.lengthM()));
        assertNull(byKp.notes());
        assertEquals(31L, byKp.executionPackageId(), "The package of its track, which its profiles say");
        assertEquals(0, new BigDecimal("1180.250").compareTo(said.lengthM()));

        assertThrows(DuplicateCodeException.class, () -> wireRuns.create(new WireRunRequest("c-01", track, BigDecimal.ONE, BigDecimal.TEN, null, null)));
        assertThrows(ValidationException.class, () -> wireRuns.create(new WireRunRequest("C-03", track, BigDecimal.TEN, BigDecimal.ONE, null, null)));
        assertThrows(ValidationException.class, () -> wireRuns.create(new WireRunRequest("C-04", track, BigDecimal.TEN, BigDecimal.TEN, null, null)),
                "Two equal kp and no length");
        assertEquals("C-01", wireRuns.create(new WireRunRequest("C-01", randomId(), BigDecimal.ONE, BigDecimal.TEN, null, null)).code(),
                "The code is unique within its track");

        assertEquals(List.of("C-01", "C-02"), wireRuns.search(null, track, true, PageRequest.of(0, 10,
                org.springframework.data.domain.Sort.by("startKp", "id"))).content().stream().map(WireRunResponse::code).toList());
    }

    @Test
    void aWireRunIsPatchedWithTheVersionReadAndItsHistoryIsKept() {
        long track = randomId();
        WireRunResponse created = wireRuns.create(new WireRunRequest("C-10", track, new BigDecimal("0"), new BigDecimal("900"), null, "nota"));

        WireRunResponse patched = wireRuns.patch(created.id(), new MergePatch<>(
                new WireRunUpdateRequest(null, null, null, new BigDecimal("912.4"), null, null, created.version()), Set.of("notes")));

        assertEquals(0, new BigDecimal("912.4").compareTo(patched.lengthM()));
        assertNull(patched.notes(), "Emptied by the patch");
        assertEquals("C-10", patched.code());
        assertThrows(StaleVersionException.class, () -> wireRuns.patch(created.id(),
                MergePatch.of(new WireRunUpdateRequest(null, null, null, BigDecimal.ONE, null, null, created.version()))));
        assertThrows(ValidationException.class, () -> wireRuns.patch(created.id(), new MergePatch<>(
                new WireRunUpdateRequest(null, null, null, null, null, null, patched.version()), Set.of("lengthM"))), "Its length cannot be emptied");
        assertThrows(ValidationException.class, () -> wireRuns.patch(created.id(),
                MergePatch.of(new WireRunUpdateRequest(null, new BigDecimal("950"), null, null, null, null, patched.version()))),
                "Its start after its end");

        assertEquals(2, wireRuns.findRevisions(created.id(), PageRequest.of(0, 10)).content().size());

        wireRuns.delete(created.id());
        assertThrows(NotFoundException.class, () -> wireRuns.findById(created.id()));
    }

    /** La propuesta sale de los perfiles con anclaje de la via, en su orden fisico; no guarda nada. */
    @Test
    void theWireRunsOfATrackAreProposedFromItsAnchorages() {
        long track = randomId();
        Map<String, Object> mid = Map.of("anchorages", List.of(Map.of("id", 1, "code", "CP+AnMC")));
        Map<String, Object> feeder = Map.of("anchorages", List.of(Map.of("id", 2, "code", "AnFW")));
        handle(CONFIGURATION, profile(randomId(), "A-1", track, 9L, "1000", 1, mid), 1L);
        handle(CONFIGURATION, profile(randomId(), "P-2", track, 9L, "1060", 2, Map.of()), 2L);
        handle(CONFIGURATION, profile(randomId(), "F-3", track, 9L, "1400", 3, feeder), 3L);
        handle(CONFIGURATION, profile(randomId(), "A-4", track, 9L, "2200", 4, mid), 4L);

        List<WireRunProposal> every = wireRuns.propose(track, null);
        assertEquals(List.of("A-1", "F-3"), every.stream().map(WireRunProposal::startProfile).toList());
        assertEquals(0, new BigDecimal("400").compareTo(every.getFirst().lengthM()));

        List<WireRunProposal> tension = wireRuns.propose(track, "anmc");
        assertEquals(1, tension.size(), "Only the anchorages of the messenger and the contact wire");
        assertEquals("A-1", tension.getFirst().startProfile());
        assertEquals("A-4", tension.getFirst().endProfile());
        assertEquals(0, new BigDecimal("1200").compareTo(tension.getFirst().lengthM()));
        assertFalse(tension.getFirst().exists());
        assertTrue(wireRuns.search(null, track, null, PageRequest.of(0, 10)).content().isEmpty(), "Nothing was saved");

        wireRuns.create(new WireRunRequest(tension.getFirst().code(), track, tension.getFirst().startKp(), tension.getFirst().endKp(), null, null));
        assertTrue(wireRuns.propose(track, "AnMC").getFirst().exists(), "Now there is one with those kp");
        assertTrue(wireRuns.propose(randomId(), null).isEmpty(), "A track nobody knows");
    }

    // ------------------------------------------------------------------------------------------------

    private void handle(String source, IncomingEvent event, Long sequenceNumber) {
        IncomingEventHandler handler = handlers.stream()
                .filter(candidate -> candidate.sourceService().equals(source) && candidate.entityName().equals(event.entityName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No handler for " + source + " " + event.entityName()));
        handler.handle(event, new IncomingEventContext(source, sequenceNumber, UUID.randomUUID().toString()));
    }

    private WorkElement element(WorkElementType type, Long id) {
        return elements.findByTypeAndSourceEntityId(type, id).orElseThrow(() -> new AssertionError(type + " " + id + " is not kept"));
    }

    private static long id(IncomingEvent event) {
        return ((Number) event.values().get("id")).longValue();
    }

    private IncomingEvent masterDataExample(String entity) throws IOException {
        try (InputStream body = BusinessLayerTest.class.getResourceAsStream("/contracts/mto-configuration/master-data-" + entity + "-updated.json")) {
            return json.readValue(Objects.requireNonNull(body), MasterDataChangedMessage.class).toIncomingEvent().data();
        }
    }

    private IncomingEvent teamExample(String event) throws IOException {
        try (InputStream body = BusinessLayerTest.class.getResourceAsStream("/contracts/mto-resources/team-" + event + ".json")) {
            return json.readValue(Objects.requireNonNull(body), IncomingEventMessage.class).data();
        }
    }

    private static IncomingEvent profile(long id, String code, long trackId, Long executionPackageId, String kp, int order,
                                         Map<String, Object> extras) {
        return new IncomingEvent("profile", String.valueOf(id), "updated", profileValues(id, code, trackId, executionPackageId, kp, order, extras));
    }

    private static Map<String, Object> profileValues(long id, String code, long trackId, Long executionPackageId, String kp, int order,
                                                     Map<String, Object> extras) {
        Map<String, Object> track = new HashMap<>();
        track.put("id", trackId);
        track.put("name", "TRACK " + trackId);
        track.put("enabled", true);
        track.put("stationIds", List.of());
        track.put("executionPackageId", executionPackageId);
        Map<String, Object> values = new HashMap<>();
        values.put("id", id);
        values.put("profileId", code);
        values.put("kp", new BigDecimal(kp));
        values.put("orderInTrack", order);
        values.put("track", track);
        values.put("anchorages", List.of());
        values.put("sectionings", List.of());
        values.put("cantilevers", List.of());
        values.putAll(extras);
        return values;
    }

    private static IncomingEvent cantilever(long id, String typeCode, long profileId, long trackId, String kp, String eventName) {
        return event("cantilever", id, eventName, Map.of("id", id, "cantileverType", Map.of("id", 1, "code", typeCode),
                "profile", Map.of("id", profileId, "profileId", "P", "kp", new BigDecimal(kp), "trackId", trackId)));
    }

    private static IncomingEvent event(String entity, long id, String eventName, Map<String, Object> values) {
        return new IncomingEvent(entity, String.valueOf(id), eventName, values);
    }

    /** Un id que no choca con los de otros casos ni con los de otra ejecucion sobre la misma base. */
    private static long randomId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE / 4);
    }

    /** El publicador que apunta en vez de escribir en el outbox. */
    static final class RecordingEventPublisher implements DomainEventPublisher {
        final List<DomainEvent> published = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void publish(DomainEvent event) {
            published.add(event);
        }

        @Override
        public void publish(UUID operationId, DomainEvent event) {
            published.add(event);
        }

        @Override
        public boolean isEnabled() {
            return true;
        }
    }
}
