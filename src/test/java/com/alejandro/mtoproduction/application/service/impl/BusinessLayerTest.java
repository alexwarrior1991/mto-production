package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.activity.ActivityResponse;
import com.alejandro.mtoproduction.application.dto.activity.ActivityUpdateRequest;
import com.alejandro.mtoproduction.application.dto.common.MergePatch;
import com.alejandro.mtoproduction.application.dto.marking.MarkingRequest;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResultResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingStatusResponse;
import com.alejandro.mtoproduction.application.dto.messaging.DomainEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventMessage;
import com.alejandro.mtoproduction.application.dto.messaging.MasterDataChangedMessage;
import com.alejandro.mtoproduction.application.dto.progress.ActivityProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;
import com.alejandro.mtoproduction.application.dto.progress.ProgressSummaryResponse;
import com.alejandro.mtoproduction.application.dto.progress.StageProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.TeamPerformanceResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressSummaryResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportRequest;
import com.alejandro.mtoproduction.application.dto.report.DailyReportResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportSummaryResponse;
import com.alejandro.mtoproduction.application.dto.report.DailyReportUpdateRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntriesRequest;
import com.alejandro.mtoproduction.application.dto.report.ProgressEntryResponse;
import com.alejandro.mtoproduction.application.dto.report.ReportPeopleRequest;
import com.alejandro.mtoproduction.application.dto.report.ReportPersonRequest;
import com.alejandro.mtoproduction.application.dto.report.ReportVehicleResponse;
import com.alejandro.mtoproduction.application.dto.report.ReportVehiclesRequest;
import com.alejandro.mtoproduction.application.dto.target.TargetRequest;
import com.alejandro.mtoproduction.application.dto.target.TargetResponse;
import com.alejandro.mtoproduction.application.dto.material.MaterialUsageRequest;
import com.alejandro.mtoproduction.application.dto.material.MaterialUsageResponse;
import com.alejandro.mtoproduction.application.exception.ProgressRuleException;
import com.alejandro.mtoproduction.application.exception.StockRejectedException;
import com.alejandro.mtoproduction.application.exception.StockUnavailableException;
import com.alejandro.mtoproduction.application.service.MaterialUsageService;
import com.alejandro.mtoproduction.application.service.StockClient;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialSyncStatus;
import com.alejandro.mtoproduction.application.exception.ReportRuleException;
import com.alejandro.mtoproduction.application.exception.ScopeDeniedException;
import com.alejandro.mtoproduction.application.service.DailyReportService;
import com.alejandro.mtoproduction.application.service.ProgressMarkingService;
import com.alejandro.mtoproduction.application.service.ProductionDashboardService;
import com.alejandro.mtoproduction.application.service.ProgressService;
import com.alejandro.mtoproduction.application.service.TargetService;
import com.alejandro.mtoproduction.configuration.security.SecurityRoles;
import com.alejandro.mtoproduction.domain.model.ActivitySituation;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ReportPersonRole;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import com.alejandro.mtoproduction.application.dto.team.FleetVehicleResponse;
import com.alejandro.mtoproduction.application.dto.team.TeamResponse;
import com.alejandro.mtoproduction.application.dto.team.TeamVehicleResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunProposal;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunResponse;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunUpdateRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunsFromProposalsRequest;
import com.alejandro.mtoproduction.application.dto.wirerun.WireRunsFromProposalsResponse;
import com.alejandro.mtoproduction.application.exception.DuplicateCodeException;
import com.alejandro.mtoproduction.application.exception.IdempotencyKeyConflictException;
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
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.function.Function;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.domain.model.TrackMapLayout;
import com.alejandro.mtoproduction.application.dto.progress.TrackMapResponse;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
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
@SuppressWarnings("unchecked")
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

        @Bean
        @Primary
        FakeStockClient fakeStockClient() {
            return new FakeStockClient();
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
    @Autowired
    private DailyReportService reports;
    @Autowired
    private ProgressService progress;
    @Autowired
    private ProductionDashboardService dashboard;
    @Autowired
    private InfrastructureNameRepository names;
    @Autowired
    private ProgressMarkingService markings;
    @Autowired
    private TargetService targets;
    @Autowired
    private RecordingEventPublisher events;
    @Autowired
    private MaterialUsageService materials;

    @Autowired
    private com.alejandro.mtoproduction.application.service.IdempotencyPurgeService idempotencyPurge;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired
    private FakeStockClient stock;
    @Autowired
    private MaterialUsageServiceImpl materialsImpl;
    @Autowired
    private StockSyncRetryServiceImpl stockRetry;
    @Autowired
    private com.alejandro.mtoproduction.infrastructure.persistence.repository.SessionAdvisoryLock sessionLock;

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

    /** Un seccionador de poste que llega antes que su perfil toma de el su via, su kp y su paquete cuando llega. */
    @Test
    void aDisconnectorThatArrivesBeforeItsPoleTakesItsTrackWhenThePoleArrives() {
        long track = randomId();
        long profileId = randomId();
        long onPole = randomId();
        handle(CONFIGURATION, event("disconnector", onPole, "updated", Map.of("id", onPole, "name", "S-20",
                "profile", Map.of("id", profileId))), 1L);
        assertNull(element(WorkElementType.DISCONNECTOR, onPole).getTrackId(), "Its pole has not arrived yet");

        handle(CONFIGURATION, profile(profileId, "P-9", track, 31L, "1200", 7, Map.of()), 2L);

        WorkElement pole = element(WorkElementType.DISCONNECTOR, onPole);
        assertEquals(track, pole.getTrackId());
        assertEquals(0, new BigDecimal("1200").compareTo(pole.getKp()));
        assertEquals(7, pole.getOrderInTrack());
        assertEquals(31L, pole.getExecutionPackageId());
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

        // El borrado de uno que nunca se vio deja su lapida: un alta mas vieja que llegue despues no lo da de alta.
        long unseen = randomId();
        Map<String, Object> onlyId = new HashMap<>();
        onlyId.put("id", unseen);
        onlyId.put("track", null);
        handle(CONFIGURATION, new IncomingEvent("profile", String.valueOf(unseen), "deleted", onlyId), 20L);
        assertFalse(element(WorkElementType.PROFILE, unseen).isEnabled());
        handle(CONFIGURATION, profile(unseen, "P-LATE", track, 9L, "130", 3, Map.of()), 19L);
        assertFalse(element(WorkElementType.PROFILE, unseen).isEnabled(), "An older create does not bring it in");
        handle(CONFIGURATION, profile(unseen, "P-LATE", track, 9L, "130", 3, Map.of()), 21L);
        WorkElement recreated = element(WorkElementType.PROFILE, unseen);
        assertTrue(recreated.isEnabled(), "A newer one does");
        assertEquals("P-LATE", recreated.getCode());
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
        assertEquals(List.of("RR-07", "VAN-02"), team.vehicles().stream().map(TeamVehicleResponse::code).toList());
        assertEquals(List.of(true, false), team.vehicles().stream().map(TeamVehicleResponse::main).toList());
        assertEquals(UUID.fromString("f0000000-0000-4000-8000-000000000007"), team.vehicles().getFirst().id());
        assertEquals("6f1b1c8e-0000-4000-8000-000000000003", team.leader().userId(), "The Keycloak user the event brings");
        assertNull(team.members().getFirst().userId());

        ProductionTeam row = teamRows.findById(id).orElseThrow();
        assertEquals(Set.of("equipo.jefe", "equipo.supervisor", "equipo.jefe-supervisores", "equipo.operario"), Set.copyOf(row.getUsernames()));
        assertTrue(row.worksIn(5L));
        assertFalse(row.worksIn(9L));
        assertTrue(teamRows.findActiveByUsername("equipo.operario").stream().anyMatch(found -> found.getId().equals(id)));
        assertTrue(teams.findAll(true, 5L).stream().anyMatch(found -> found.id().equals(id)));
        assertTrue(teams.findAll(true, 9L).stream().noneMatch(found -> found.id().equals(id)));
    }

    /** Un evento sin {@code vehicles} (un emisor anterior) dice solo su vehiculo por defecto: ese es el unico, el principal. */
    @Test
    void aTeamEventWithoutItsVehiclesTakesTheDefaultOneAsItsOnlyVehicle() throws IOException {
        Map<String, Object> values = new HashMap<>(teamExample("updated").values());
        values.put("discipline", "CONSTRUCTION");
        values.remove("vehicles");
        UUID withDefault = UUID.randomUUID();
        handle(RESOURCES, new IncomingEvent("team", withDefault.toString(), "created", values), 1L);

        TeamResponse team = teams.findById(withDefault);
        assertEquals("RR-07", team.defaultVehicleCode());
        assertEquals(1, team.vehicles().size());
        assertEquals("RR-07", team.vehicles().getFirst().code());
        assertTrue(team.vehicles().getFirst().main());

        values.put("defaultVehicle", null);
        UUID without = UUID.randomUUID();
        handle(RESOURCES, new IncomingEvent("team", without.toString(), "created", values), 2L);
        assertTrue(teams.findById(without).vehicles().isEmpty());
        assertNull(teams.findById(without).defaultVehicleCode());

        // Y con la clave vacia, ninguno, aunque diga un vehiculo por defecto: la lista es la que manda.
        values.put("defaultVehicle", Map.of("id", UUID.randomUUID().toString(), "code", "RR-99"));
        values.put("vehicles", List.of());
        handle(RESOURCES, new IncomingEvent("team", without.toString(), "updated", values), 3L);
        assertTrue(teams.findById(without).vehicles().isEmpty());
    }

    /**
     * Los ejemplos de vehiculo que versiona mto-resources, por el manejador real hasta la fila: la foto minima de
     * la flota, con su marca de secuencia. Lo republicado se aplica igual, y una baja lo deja inactivo.
     */
    @Test
    void theVehicleExamplesOfResourcesBecomeTheFleetAndAnOlderEventChangesNothing() throws IOException {
        UUID id = UUID.randomUUID();
        handle(RESOURCES, new IncomingEvent("vehicle", id.toString(), "created", vehicleExample("created").values()), 5L);

        FleetVehicleResponse created = fleetVehicle(id);
        assertEquals("RR-07", created.code());
        assertEquals("Unimog 7", created.name());
        assertEquals("UNIMOG-RR", created.typeCode());
        assertEquals("Unimog road-rail", created.typeName());
        assertEquals("ROAD_RAIL", created.mobility());
        assertTrue(created.active());
        assertEquals(vehicleExample("created").values().get("available"), created.available());
        assertEquals(vehicleExample("created").values().get("operationalStatus"), created.operationalStatus());

        Map<String, Object> republished = new HashMap<>(vehicleExample("updated").values());
        republished.put("republished", true);
        handle(RESOURCES, new IncomingEvent("vehicle", id.toString(), "updated", republished), 6L);
        assertEquals("UNDER_REPAIR", fleetVehicle(id).operationalStatus(), "What is republished applies like any other");
        assertEquals(Boolean.FALSE, fleetVehicle(id).available());
        assertTrue(fleetVehicle(id).active());

        handle(RESOURCES, new IncomingEvent("vehicle", id.toString(), "deactivated", vehicleExample("deactivated").values()), 8L);
        assertFalse(fleetVehicle(id).active());
        assertTrue(teams.findVehicles(true).stream().noneMatch(vehicle -> vehicle.id().equals(id)));

        handle(RESOURCES, new IncomingEvent("vehicle", id.toString(), "updated", vehicleExample("updated").values()), 7L);
        assertFalse(fleetVehicle(id).active(), "An older event does not bring it back");

        // Una baja sin nada mas desactiva el que se conocia; un alta sin su codigo falla, y acaba en la DLQ.
        UUID bare = UUID.randomUUID();
        handle(RESOURCES, new IncomingEvent("vehicle", bare.toString(), "created", vehicleExample("created").values()), 1L);
        handle(RESOURCES, new IncomingEvent("vehicle", bare.toString(), "deactivated", Map.of()), 2L);
        assertFalse(fleetVehicle(bare).active());
        assertThrows(IllegalArgumentException.class,
                () -> handle(RESOURCES, new IncomingEvent("vehicle", UUID.randomUUID().toString(), "created", Map.of()), 1L));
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

    /**
     * Los equipos de compensacion aplican solo donde se ancla la catenaria (lo dicen los codigos de anclaje del
     * perfil), y el macizo de anclaje, solo donde hay macizo: un seccionamiento o un anclaje de retorno no cuentan.
     */
    @Test
    void theTensioningDevicesApplyOnlyWhereTheCatenaryIsAnchored() {
        long ep = randomId();
        long track = randomId();
        long anchored = randomId();
        long overlap = randomId();
        handle(CONFIGURATION, profile(anchored, "A-1", track, ep, "1000", 1, Map.of("anchorages", List.of(Map.of("id", 1, "code", "CP+AnMC")),
                "anchorageFoundation", Map.of("id", 7, "code", "AnMC"))), null);
        handle(CONFIGURATION, profile(overlap, "P-2", track, ep, "1060", 2, Map.of("anchorages", List.of(Map.of("id", 2, "code", "IO"),
                Map.of("id", 3, "code", "AnRW")))), null);

        ProgressSummaryResponse summary = progress.summary(ep);
        assertEquals(0, BigDecimal.ONE.compareTo(activity(summary, "TENSIONING_DEVICES").total()), "Only the profile with CP+AnMC");
        assertEquals(0, BigDecimal.ONE.compareTo(activity(summary, "ANCHOR_FOUNDATION").total()), "Only the one with an anchor foundation");
        assertTrue(element(WorkElementType.PROFILE, anchored).admits(WorkApplicability.WITH_TENSIONING));
        assertFalse(element(WorkElementType.PROFILE, overlap).admits(WorkApplicability.WITH_TENSIONING));
        assertFalse(element(WorkElementType.PROFILE, overlap).admits(WorkApplicability.WITH_ANCHORAGE));

        UUID team = constructionTeam(ep);
        DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null));
        assertEquals(1, add(report.id(), "TENSIONING_DEVICES", element(WorkElementType.PROFILE, anchored).getId()).size());
        assertThrows(ValidationException.class, () -> add(report.id(), "TENSIONING_DEVICES", element(WorkElementType.PROFILE, overlap).getId()),
                "A profile where the catenary is not anchored has no tensioning device");
    }

    @Test
    void theCatalogueIsSeededInTheOrderOfTheWorks() {
        List<ActivityResponse> catalogue = activities.findAll();

        List<String> codes = catalogue.stream().map(ActivityResponse::code).toList();
        assertTrue(codes.containsAll(List.of("SETTING_OUT", "FOUNDATION_EXCAVATION", "FOUNDATION_CONCRETE", "ANCHOR_FOUNDATION",
                "POLE_ERECTION", "PORTAL", "POLE_DRESSING", "CANTILEVER_ASSEMBLY", "FEEDER_STRINGING", "MESSENGER_STRINGING",
                "CONTACT_WIRE_STRINGING", "DROPPERS", "ADJUSTMENT", "DISCONNECTORS", "SECTION_INSULATORS", "EARTHING", "FINAL_CHECK",
                "CANTILEVER_PREASSEMBLY", "TENSIONING_DEVICES", "CANTILEVER_ADJUSTMENT",
                "RIGID_SUPPORT", "FEEDER_CABLE", "RETURN_CABLE", "RIGID_BAR_ASSEMBLY", "RIGID_CONTACT_WIRE")));
        assertEquals(25, catalogue.size());
        // Cada actividad de tendido dice a que sistemas aplica, y las demas a ninguno: las seis de siempre siguen en la
        // flexible, y la rigida, el feeder y el retorno traen las suyas.
        Map<String, List<WireSystem>> systems = catalogue.stream().collect(Collectors.toMap(ActivityResponse::code, ActivityResponse::wireSystems));
        assertEquals(List.of(WireSystem.FLEXIBLE), systems.get("MESSENGER_STRINGING"));
        assertEquals(List.of(WireSystem.FLEXIBLE), systems.get("FEEDER_STRINGING"));
        assertEquals(List.of(WireSystem.FLEXIBLE, WireSystem.TRAMWAY), systems.get("CONTACT_WIRE_STRINGING"));
        assertEquals(List.of(WireSystem.FLEXIBLE, WireSystem.TRAMWAY, WireSystem.RIGID), systems.get("ADJUSTMENT"));
        assertEquals(List.of(WireSystem.RIGID), systems.get("RIGID_BAR_ASSEMBLY"));
        assertEquals(List.of(WireSystem.FEEDER), systems.get("FEEDER_CABLE"));
        assertEquals(List.of(WireSystem.RETURN), systems.get("RETURN_CABLE"));
        assertTrue(systems.get("POLE_ERECTION").isEmpty());
        assertEquals(WorkApplicability.CONVENTIONAL, activities.findByCode("POLE_ERECTION").applicability());
        assertEquals(WorkApplicability.CONVENTIONAL, activities.findByCode("CANTILEVER_ASSEMBLY").applicability());
        assertEquals(WorkApplicability.RIGID, activities.findByCode("RIGID_SUPPORT").applicability());
        // Como las instrucciones de montaje: la mensula se construye en taller, se monta y, con la catenaria ya
        // pendolada, se repasa; los equipos de compensacion van antes de tender.
        assertTrue(codes.indexOf("CANTILEVER_PREASSEMBLY") < codes.indexOf("CANTILEVER_ASSEMBLY"));
        assertTrue(codes.indexOf("TENSIONING_DEVICES") < codes.indexOf("MESSENGER_STRINGING"));
        assertTrue(codes.indexOf("DROPPERS") < codes.indexOf("CANTILEVER_ADJUSTMENT"));
        assertEquals(WorkApplicability.WITH_TENSIONING, activities.findByCode("TENSIONING_DEVICES").applicability());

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

        // Sin codigo, los anclajes de la catenaria: el de feeder no delimita un canton.
        List<WireRunProposal> catenary = wireRuns.propose(track, null);
        assertEquals(List.of("A-1 > A-4"), catenary.stream().map(run -> run.startProfile() + " > " + run.endProfile()).toList());
        assertNull(catenary.getFirst().warning());
        assertTrue(wireRuns.propose(track, "AnFW").isEmpty(), "One feeder anchorage alone gives no run");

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

    /**
     * En una via de metro la propuesta sale por sistemas: la rigida, de solape a solape, la dicen sus soportes; lo
     * que va con poste, de sus anclajes, y es flexible o tranviaria segun se pida.
     */
    @Test
    void theWireRunsOfAMetroTrackAreProposedForEachCatenarySystem() {
        long track = randomId();
        Map<String, Object> rigid = Map.of("supportType", Map.of("id", 9, "code", "OCR SUPPORT"));
        Map<String, Object> rigidOverlap = Map.of("supportType", Map.of("id", 9, "code", "OCR SUPPORT"),
                "sectionings", List.of(Map.of("id", 1, "code", "S/A"), Map.of("id", 2, "code", "OVERLAP")));
        Map<String, Object> pole = Map.of("supportType", Map.of("id", 3, "code", "FLEXIBLE"));
        Map<String, Object> anchored = Map.of("supportType", Map.of("id", 4, "code", "DOUBLE CANTILEVER"),
                "anchorages", List.of(Map.of("id", 5, "code", "An1CW")));
        handle(CONFIGURATION, profile(randomId(), "R-1", track, 9L, "0", 1, rigid), null);
        handle(CONFIGURATION, profile(randomId(), "R-2", track, 9L, "200", 2, rigidOverlap), null);
        // Sin tipo de soporte: no parte el tramo de rigida.
        handle(CONFIGURATION, profile(randomId(), "R-X", track, 9L, "300", 3, Map.of()), null);
        handle(CONFIGURATION, profile(randomId(), "R-3", track, 9L, "450", 4, rigid), null);
        handle(CONFIGURATION, profile(randomId(), "P-1", track, 9L, "460", 5, pole), null);
        handle(CONFIGURATION, profile(randomId(), "P-2", track, 9L, "800", 6, anchored), null);
        handle(CONFIGURATION, profile(randomId(), "P-3", track, 9L, "1500", 7, anchored), null);

        List<WireRunProposal> proposed = wireRuns.propose(track, null, null);
        assertEquals(List.of("C-01 R-1>R-2 RIGID", "C-02 R-2>R-3 RIGID", "C-03 P-1>P-2 FLEXIBLE", "C-04 P-2>P-3 FLEXIBLE"),
                proposed.stream().map(run -> run.code() + " " + run.startProfile() + ">" + run.endProfile() + " " + run.system()).toList());
        assertEquals(List.of(WireSystem.RIGID, WireSystem.RIGID, WireSystem.TRAMWAY, WireSystem.TRAMWAY),
                wireRuns.propose(track, null, WireSystem.TRAMWAY).stream().map(WireRunProposal::system).toList(),
                "The rigid ones are rigid whatever is asked for the rest");
        assertThrows(ValidationException.class, () -> wireRuns.propose(track, null, WireSystem.FEEDER),
                "Without an anchorage code the proposal is of the catenary");
        assertEquals(List.of(WireSystem.FEEDER), wireRuns.propose(track, "An1CW", WireSystem.FEEDER).stream().map(WireRunProposal::system).toList(),
                "With a code, the system asked for, from end to end of the track");

        // Ya existe el de esos kp y ese sistema; uno de otro sistema entre los mismos kp no lo tapa.
        WireRunProposal first = proposed.getFirst();
        wireRuns.create(new WireRunRequest("F-01", track, first.startKp(), first.endKp(), null, null, WireSystem.FEEDER));
        assertFalse(wireRuns.propose(track, null, null).getFirst().exists());
        wireRuns.create(new WireRunRequest(first.code(), track, first.startKp(), first.endKp(), null, null, first.system()));
        assertEquals(List.of(true, false, false, false), wireRuns.propose(track, null, null).stream().map(WireRunProposal::exists).toList());
    }

    // ------------------------------------------------------------------------------------------------
    // Los partes diarios y el avance
    // ------------------------------------------------------------------------------------------------

    /** El dia entero de un equipo: nace el parte con su dotacion, se registra, se envia, cuenta, y se aprueba. */
    @Test
    void aDailyReportIsBornWithTheCrewRecordsProgressAndCountsOnceSubmitted() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> profiles = profilesWithFoundation(track, ep, 4);

        DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, " Macizos del tramo 1 ", null));

        assertTrue(report.code().matches("PR-\\d{6}"));
        assertEquals(DailyReportStatus.DRAFT, report.status());
        assertEquals("Macizos del tramo 1", report.notes());
        assertEquals(5, report.people().size(), "The leader and the four linemen of the team");
        assertEquals(ReportPersonRole.LEADER, report.people().getFirst().role());
        assertEquals(0, new BigDecimal("40").compareTo(report.personHours()), "Eight hours each");
        assertEquals(teams.findById(team).vehicles().stream().map(TeamVehicleResponse::id).collect(Collectors.toSet()),
                report.vehicles().stream().map(ReportVehicleResponse::vehicleId).collect(Collectors.toSet()), "The vehicles of the team");

        List<ProgressEntryResponse> recorded = reports.addEntries(report.id(),
                new ProgressEntriesRequest("foundation_concrete", profiles.subList(0, 2), null, null, "Hormigon HA-25"));

        assertEquals(2, recorded.size());
        assertEquals("FOUNDATION_CONCRETE", recorded.getFirst().activityCode());
        assertEquals(WorkUnit.UNIT, recorded.getFirst().unit());
        assertEquals(0, BigDecimal.ONE.compareTo(recorded.getFirst().quantity()));
        assertNotNull(recorded.getFirst().warning(), "The excavation is not recorded: a warning, not a refusal");
        assertTrue(recorded.getFirst().warning().contains("Excavaci"));

        // En borrador esta registrado, pero todavia no cuenta.
        ActivityProgressResponse before = activity(progress.summary(ep), "FOUNDATION_CONCRETE");
        assertEquals(0, new BigDecimal("4").compareTo(before.total()));
        assertEquals(0, BigDecimal.ZERO.compareTo(before.done()));
        assertEquals(TrackProgressResponse.CellState.DRAFT, cell(track, profiles.get(0), "FOUNDATION_CONCRETE").state());
        assertEquals(TrackProgressResponse.CellState.PENDING, cell(track, profiles.get(2), "FOUNDATION_CONCRETE").state());

        DailyReportResponse submitted = reports.submit(report.id());

        assertEquals(DailyReportStatus.SUBMITTED, submitted.status());
        assertNotNull(submitted.submittedAt());
        ActivityProgressResponse after = activity(progress.summary(ep), "FOUNDATION_CONCRETE");
        assertEquals(0, new BigDecimal("2").compareTo(after.done()));
        assertEquals(0, new BigDecimal("2").compareTo(after.pending()));
        assertEquals(0, new BigDecimal("0.5").compareTo(after.ratio()));
        TrackProgressResponse.Cell done = cell(track, profiles.get(0), "FOUNDATION_CONCRETE");
        assertEquals(TrackProgressResponse.CellState.DONE, done.state());
        assertEquals(report.code(), done.reportCode());

        DomainEvent event = eventsOf(report.id()).getLast();
        assertEquals("submitted", event.eventName());
        assertEquals(report.code(), event.values().get("code"));
        assertEquals(2L, event.values().get("entries"));
        assertEquals(5L, event.values().get("people"));
        assertEquals("equipo.jefe", ((Map<?, ?>) event.values().get("leader")).get("username"));

        assertThrows(ReportRuleException.class, () -> reports.addEntries(report.id(),
                new ProgressEntriesRequest("FOUNDATION_CONCRETE", profiles.subList(2, 3), null, null, null)), "A submitted report is not edited");

        DailyReportResponse approved = reports.approve(report.id());
        assertEquals(DailyReportStatus.APPROVED, approved.status());
        assertEquals("approved", eventsOf(report.id()).getLast().eventName());
        assertThrows(ReportRuleException.class, () -> reports.reject(report.id(), "tarde"), "An approved report does not go back");
        assertThrows(ReportRuleException.class, () -> reports.delete(report.id()));
        assertFalse(reports.findRevisions(report.id(), PageRequest.of(0, 10)).content().isEmpty());
    }

    @Test
    void onlyWhatAppliesAndIsOfThePackageOfTheReportIsRecorded() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        long bare = randomId();
        long foreign = randomId();
        long cantilever = randomId();
        handle(CONFIGURATION, profile(bare, "P-BARE", track, ep, "10", 1, Map.of("cantilevers", List.of(Map.of("id", cantilever)))), 1L);
        handle(CONFIGURATION, profile(foreign, "P-FOREIGN", randomId(), randomId(), "10", 1, Map.of("foundation", Map.of("id", 1, "code", "M1"))), 2L);
        UUID bareId = element(WorkElementType.PROFILE, bare).getId();
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, null, null)).id();

        assertThrows(ValidationException.class, () -> add(report, "FOUNDATION_CONCRETE", bareId), "It has no foundation");
        assertThrows(ValidationException.class, () -> add(report, "FOUNDATION_CONCRETE", element(WorkElementType.PROFILE, foreign).getId()),
                "Of another execution package");
        assertThrows(ValidationException.class, () -> add(report, "CANTILEVER_ASSEMBLY", bareId), "A cantilever activity on a profile");
        assertThrows(ValidationException.class, () -> reports.addEntries(report,
                new ProgressEntriesRequest("POLE_ERECTION", List.of(bareId, bareId), null, null, null)), "Twice in the list");
        assertThrows(ValidationException.class, () -> reports.addEntries(report,
                new ProgressEntriesRequest("POLE_ERECTION", List.of(bareId), null, new BigDecimal("2"), null)), "Units, not a quantity");
        assertThrows(ValidationException.class, () -> reports.addEntries(report,
                new ProgressEntriesRequest("MESSENGER_STRINGING", List.of(bareId), null, null, null)), "Metres on a wire run");
        assertThrows(NotFoundException.class, () -> add(report, "NO_SUCH", bareId));
        assertThrows(NotFoundException.class, () -> add(report, "POLE_ERECTION", UUID.randomUUID()));

        assertNull(add(report, "SETTING_OUT", bareId).getFirst().warning(), "The first activity has none before it");
        assertNull(add(report, "POLE_ERECTION", bareId).getFirst().warning(), "Setting out is done, and the foundation does not apply");
        assertEquals(1, add(report, "CANTILEVER_ASSEMBLY", element(WorkElementType.CANTILEVER, cantilever).getId()).size());
        assertEquals(3, reports.findById(report).entries().size());
    }

    /** Un elemento se hace una vez por actividad, en cualquier parte: el segundo que lo registra recibe un 409. */
    @Test
    void anElementIsDoneOncePerActivityWhicheverReportRecordsIt() throws Exception {
        long ep = randomId();
        long track = randomId();
        UUID first = constructionTeam(ep);
        UUID second = constructionTeam(ep);
        List<UUID> profiles = profilesWithFoundation(track, ep, 1);
        UUID one = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, first, ep, null, null)).id();
        UUID other = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, second, ep, null, null)).id();

        add(one, "SETTING_OUT", profiles.getFirst());
        ProgressRuleException again = assertThrows(ProgressRuleException.class, () -> add(other, "SETTING_OUT", profiles.getFirst()));
        assertTrue(again.getMessage().contains(reports.findById(one).code()), "It says where it already is");

        // Dos equipos a la vez sobre el mismo poste: el indice unico deja pasar a uno.
        List<Throwable> failures = runAtOnce(
                () -> add(one, "POLE_ERECTION", profiles.getFirst()),
                () -> add(other, "POLE_ERECTION", profiles.getFirst()));
        assertEquals(1, failures.size(), "Exactly one of the two is refused: " + failures);
        assertEquals(1, reports.findById(one).entries().size() + reports.findById(other).entries().size() - 1);

        // Quitar la linea deja el elemento libre otra vez.
        UUID entry = reports.findById(one).entries().stream().filter(line -> line.activityCode().equals("SETTING_OUT")).findFirst().orElseThrow().id();
        reports.deleteEntry(one, entry);
        assertEquals(1, add(other, "SETTING_OUT", profiles.getFirst()).size());
        assertThrows(NotFoundException.class, () -> reports.deleteEntry(one, entry));
    }

    /** Lo que dos peticiones a la vez dejan pasar hasta el indice unico se dice con el codigo de su regla. */
    @Test
    void aUniqueIndexHitInARaceIsSaidWithTheCodeOfItsRule() {
        var handler = new com.alejandro.mtoproduction.infrastructure.web.exception.GlobalExceptionHandler();
        var request = new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/production/daily-reports/x/entries");
        java.util.function.Function<String, String> codeOf = constraint -> handler.handleDataIntegrity(
                new org.springframework.dao.DataIntegrityViolationException("could not execute statement",
                        new RuntimeException("duplicate key value violates unique constraint \"" + constraint + "\"")), request)
                .getBody().errorCode();

        assertEquals("PRG-001", codeOf.apply("uq_progress_entry_activity_element"));
        assertEquals("RPT-001", codeOf.apply("uq_daily_report_team_date_shift"));
        assertEquals("APP-409", codeOf.apply("uq_daily_report_person"));
    }

    /** Los metros de un canton admiten parciales y no pasan de su longitud, tampoco con dos partes a la vez. */
    @Test
    void theMetresRecordedOnAWireRunNeverPassItsLength() throws Exception {
        long ep = randomId();
        long track = randomId();
        UUID first = constructionTeam(ep);
        UUID second = constructionTeam(ep);
        profilesWithFoundation(track, ep, 1);
        WireRunResponse run = wireRuns.create(new WireRunRequest("C-01", track, new BigDecimal("0"), new BigDecimal("1000"), null, null));
        WireRunResponse foreign = wireRuns.create(new WireRunRequest("C-01", randomId(), BigDecimal.ZERO, BigDecimal.TEN, null, null));
        UUID one = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, first, ep, null, null)).id();
        UUID other = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, second, ep, null, null)).id();

        ProgressEntryResponse partial = reports.addEntries(one,
                new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("400.5"), "Primera bobina")).getFirst();
        assertEquals(WorkUnit.METRE, partial.unit());
        assertEquals(run.id(), partial.wireRun().id());
        assertThrows(ProgressRuleException.class, () -> reports.addEntries(other,
                new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("599.501"), null)), "One millimetre too many");
        assertThrows(ValidationException.class, () -> reports.addEntries(one,
                new ProgressEntriesRequest("MESSENGER_STRINGING", null, foreign.id(), BigDecimal.ONE, null)), "A wire run of another package");
        assertThrows(ValidationException.class, () -> reports.addEntries(one,
                new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), null, null)), "Without its metres");

        // Cada actividad lleva su cuenta: el hilo de contacto parte de cero en el mismo canton.
        List<Throwable> failures = runAtOnce(
                () -> reports.addEntries(one, new ProgressEntriesRequest("CONTACT_WIRE_STRINGING", null, run.id(), new BigDecimal("600"), null)),
                () -> reports.addEntries(other, new ProgressEntriesRequest("CONTACT_WIRE_STRINGING", null, run.id(), new BigDecimal("600"), null)));
        assertEquals(1, failures.size(), "600 + 600 do not fit in 1000: " + failures);
        assertTrue(failures.getFirst() instanceof ProgressRuleException, failures.toString());

        reports.submit(one);
        ActivityProgressResponse stringing = activity(progress.summary(ep), "MESSENGER_STRINGING");
        assertEquals(WorkUnit.METRE, stringing.unit());
        assertEquals(0, new BigDecimal("1000").compareTo(stringing.total()));
        assertEquals(0, new BigDecimal("400.5").compareTo(stringing.done()));
        TrackProgressResponse strip = progress.track(track);
        TrackProgressResponse.Metres metres = strip.wireRuns().getFirst().metres().get("MESSENGER_STRINGING");
        assertEquals(0, new BigDecimal("400.5").compareTo(metres.done()));
        assertEquals(ep, strip.executionPackageId());

        assertThrows(ProgressRuleException.class, () -> wireRuns.delete(run.id()), "It has progress on it");
        WireRunResponse current = wireRuns.findById(run.id());
        assertThrows(ProgressRuleException.class, () -> wireRuns.patch(run.id(), MergePatch.of(
                new WireRunUpdateRequest(null, null, null, new BigDecimal("599"), null, null, current.version()))), "600 m are recorded on it");
        assertEquals(0, new BigDecimal("600").compareTo(wireRuns.patch(run.id(), MergePatch.of(
                new WireRunUpdateRequest(null, null, null, new BigDecimal("600"), null, null, current.version()))).lengthM()));
        wireRuns.delete(foreign.id());
    }

    @Test
    void aTeamHasOneReportPerDateAndShiftAndOnlyOfItsPackages() throws Exception {
        long ep = randomId();
        UUID team = constructionTeam(ep);
        LocalDate date = LocalDate.now().minusDays(3);
        DailyReportResponse day = reports.create(new DailyReportRequest(date, WorkShift.DAY, team, ep, null, null));

        ReportRuleException twice = assertThrows(ReportRuleException.class,
                () -> reports.create(new DailyReportRequest(date, WorkShift.DAY, team, ep, null, null)));
        assertTrue(twice.getMessage().contains(day.code()));
        DailyReportResponse night = reports.create(new DailyReportRequest(date, WorkShift.NIGHT, team, ep, null, null));
        assertThrows(ReportRuleException.class, () -> reports.patch(night.id(),
                MergePatch.of(new DailyReportUpdateRequest(null, WorkShift.DAY, null, null, night.version()))), "It would be the second of the day");
        assertThrows(ValidationException.class, () -> reports.create(new DailyReportRequest(date, WorkShift.DAY, team, randomId(), null, null)),
                "The team does not work in that package");
        assertThrows(NotFoundException.class, () -> reports.create(new DailyReportRequest(date, WorkShift.DAY, UUID.randomUUID(), ep, null, null)));

        DailyReportResponse moved = reports.patch(night.id(), new MergePatch<>(
                new DailyReportUpdateRequest(date.minusDays(1), null, null, "Lluvia", night.version()), Set.of("notes")));
        assertEquals(date.minusDays(1), moved.reportDate());
        assertEquals("Lluvia", moved.incidents());
        assertThrows(StaleVersionException.class, () -> reports.patch(night.id(),
                MergePatch.of(new DailyReportUpdateRequest(null, null, "x", null, night.version()))));

        // Un equipo desactivado ya no tiene partes nuevos.
        Map<String, Object> values = new HashMap<>(teamExample("updated").values());
        values.put("discipline", "CONSTRUCTION");
        handle(RESOURCES, new IncomingEvent("team", team.toString(), "deactivated", values), null);
        assertThrows(ReportRuleException.class, () -> reports.create(new DailyReportRequest(date.minusDays(9), WorkShift.DAY, team, ep, null, null)));

        reports.delete(day.id());
        assertThrows(NotFoundException.class, () -> reports.findById(day.id()));
    }

    /** Un parte vacio solo se envia diciendo por que no se trabajo; rechazarlo lo devuelve a borrador y deja de contar. */
    @Test
    void anEmptyReportNeedsItsIncidentsAndARejectedOneStopsCounting() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> profiles = profilesWithFoundation(track, ep, 2);
        UUID empty = reports.create(new DailyReportRequest(LocalDate.now().minusDays(1), WorkShift.DAY, team, ep, null, null)).id();

        assertThrows(ReportRuleException.class, () -> reports.submit(empty), "Nothing done and no reason");
        assertThrows(ReportRuleException.class, () -> reports.approve(empty), "Not submitted");
        assertThrows(ReportRuleException.class, () -> reports.reject(empty, "motivo"), "Not submitted");
        DailyReportResponse read = reports.findById(empty);
        reports.patch(empty, MergePatch.of(new DailyReportUpdateRequest(null, null, null, "No se dio el corte de via", read.version())));
        assertEquals(DailyReportStatus.SUBMITTED, reports.submit(empty).status());

        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        add(report, "SETTING_OUT", profiles.get(0));
        reports.submit(report);
        assertEquals(0, BigDecimal.ONE.compareTo(activity(progress.summary(ep), "SETTING_OUT").done()));

        DailyReportResponse rejected = reports.reject(report, " Falta el segundo poste ");

        assertEquals(DailyReportStatus.DRAFT, rejected.status());
        assertEquals("Falta el segundo poste", rejected.rejectionReason());
        assertNotNull(rejected.rejectedAt());
        assertNull(rejected.submittedAt());
        DomainEvent event = eventsOf(report).getLast();
        assertEquals("rejected", event.eventName());
        assertEquals("Falta el segundo poste", event.values().get("rejectionReason"));
        assertEquals(0, BigDecimal.ZERO.compareTo(activity(progress.summary(ep), "SETTING_OUT").done()), "Back in a draft: it does not count");

        add(report, "SETTING_OUT", profiles.get(1));
        DailyReportResponse again = reports.submit(report);
        assertNull(again.rejectionReason(), "Submitted again, the reason is settled");
        assertEquals(0, new BigDecimal("2").compareTo(activity(progress.summary(ep), "SETTING_OUT").done()));
    }

    /** Quien trabajo es una copia editable: se quita al ausente, se ajustan las horas y se anade un refuerzo de otro equipo. */
    @Test
    void whoWorkedIsACopyOfTheCrewThatIsAdjustedAndTakesReinforcements() {
        long ep = randomId();
        UUID team = constructionTeam(ep);
        UUID otherTeam = constructionTeam(ep);
        TeamResponse own = teams.findById(team);
        UUID reinforcement = teams.findById(otherTeam).members().getFirst().personId();
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();

        DailyReportResponse changed = reports.replacePeople(report, new ReportPeopleRequest(List.of(
                new ReportPersonRequest(own.leader().personId(), new BigDecimal("10")),
                new ReportPersonRequest(own.members().get(0).personId(), new BigDecimal("6.5")),
                new ReportPersonRequest(reinforcement, new BigDecimal("4")))));

        assertEquals(3, changed.people().size());
        assertEquals(0, new BigDecimal("20.5").compareTo(changed.personHours()));
        assertEquals(List.of(ReportPersonRole.LEADER, ReportPersonRole.LINEMAN, ReportPersonRole.REINFORCEMENT),
                changed.people().stream().map(person -> person.role()).toList());
        assertTrue(changed.version() > 0, "Changing who worked changes the report");

        assertThrows(ValidationException.class, () -> reports.replacePeople(report, new ReportPeopleRequest(List.of(
                new ReportPersonRequest(UUID.randomUUID(), BigDecimal.ONE)))), "Nobody knows that person");
        assertThrows(ValidationException.class, () -> reports.replacePeople(report, new ReportPeopleRequest(List.of(
                new ReportPersonRequest(reinforcement, BigDecimal.ONE), new ReportPersonRequest(reinforcement, BigDecimal.ONE)))));
        assertEquals(3, reports.findById(report).people().size(), "A refused list changes nothing");

        // Solo de equipos activos: quien es de uno dado de baja no entra de nuevo, y quien ya estaba se queda.
        Map<String, Object> gone = new HashMap<>();
        handle(RESOURCES, new IncomingEvent("team", otherTeam.toString(), "deactivated", gone), null);
        assertFalse(teams.findById(otherTeam).active());
        UUID ofTheInactive = teams.findById(otherTeam).members().get(1).personId();
        ValidationException refused = assertThrows(ValidationException.class, () -> reports.replacePeople(report, new ReportPeopleRequest(List.of(
                new ReportPersonRequest(own.leader().personId(), BigDecimal.TEN), new ReportPersonRequest(ofTheInactive, BigDecimal.ONE)))));
        assertTrue(refused.getMessage().contains("active"));
        DailyReportResponse kept = reports.replacePeople(report, new ReportPeopleRequest(List.of(
                new ReportPersonRequest(own.leader().personId(), BigDecimal.TEN), new ReportPersonRequest(reinforcement, new BigDecimal("5")))));
        assertEquals(2, kept.people().size(), "Whoever was already in the report stays: it is a copy of that day");
    }

    /**
     * Con que se trabajo es una copia de los vehiculos del equipo que se ajusta: se quita uno, se anade uno prestado
     * de la flota, o se deja sin ninguno. Solo vehiculos activos que la flota conoce, solo en borrador y dentro del
     * ambito de quien escribe; y los eventos del parte los cuentan.
     */
    @Test
    void theVehiclesOfAReportAreACopyOfTheTeamsThatTakesBorrowedOnesOfTheFleet() {
        long ep = randomId();
        String foreman = "encargado." + UUID.randomUUID().toString().substring(0, 8);
        UUID team = constructionTeam(ep, foreman);
        List<TeamVehicleResponse> own = teams.findById(team).vehicles();
        UUID borrowed = fleetVehicle("PREST", true);
        UUID retired = fleetVehicle("BAJA", false);
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Parada por lluvia")).id();

        DailyReportResponse born = reports.findById(report);
        assertEquals(2, born.vehicles().size());
        assertEquals(own.stream().map(TeamVehicleResponse::code).sorted().toList(),
                born.vehicles().stream().map(ReportVehicleResponse::code).toList(), "By code");
        assertTrue(born.vehicles().stream().allMatch(vehicle -> "Unimog 7".equals(vehicle.name())), "With the name the fleet gives it");

        DailyReportResponse changed = reports.replaceVehicles(report, new ReportVehiclesRequest(List.of(own.getFirst().id(), borrowed)));
        assertEquals(Set.of(own.getFirst().id(), borrowed),
                changed.vehicles().stream().map(ReportVehicleResponse::vehicleId).collect(Collectors.toSet()));
        assertTrue(changed.version() > born.version(), "Changing the vehicles changes the report");

        assertThrows(ValidationException.class,
                () -> reports.replaceVehicles(report, new ReportVehiclesRequest(List.of(UUID.randomUUID()))), "The fleet does not know it");
        ValidationException inactive = assertThrows(ValidationException.class,
                () -> reports.replaceVehicles(report, new ReportVehiclesRequest(List.of(retired))));
        assertTrue(inactive.getMessage().contains("not active"));
        assertThrows(ValidationException.class,
                () -> reports.replaceVehicles(report, new ReportVehiclesRequest(List.of(borrowed, borrowed))));
        assertEquals(2, reports.findById(report).vehicles().size(), "A refused list changes nothing");

        // Uno que ya estaba se queda aunque despues se de de baja en la flota: es una copia de aquel dia.
        handle(RESOURCES, new IncomingEvent("vehicle", borrowed.toString(), "deactivated", Map.of()), null);
        assertEquals(1, reports.replaceVehicles(report, new ReportVehiclesRequest(List.of(borrowed))).vehicles().size());

        assertTrue(reports.replaceVehicles(report, new ReportVehiclesRequest(List.of())).vehicles().isEmpty(), "It may be empty");
        reports.replaceVehicles(report, new ReportVehiclesRequest(List.of(own.getFirst().id())));

        try {
            // Fuera del ambito de quien escribe, 403 SCP-403, como sus personas.
            actAs("otro." + foreman, SecurityRoles.PRODUCTION_WRITE);
            constructionTeam(ep, "otro." + foreman);
            assertThrows(ScopeDeniedException.class, () -> reports.replaceVehicles(report, new ReportVehiclesRequest(List.of())));
        } finally {
            SecurityContextHolder.clearContext();
        }

        reports.submit(report);
        List<?> published = (List<?>) eventsOf(report).getLast().values().get("vehicles");
        assertEquals(1, published.size());
        Map<?, ?> ref = (Map<?, ?>) published.getFirst();
        assertEquals(own.getFirst().id().toString(), ref.get("vehicleId"));
        assertEquals(own.getFirst().code(), ref.get("code"));
        assertEquals("Unimog 7", ref.get("name"));
        assertThrows(ReportRuleException.class, () -> reports.replaceVehicles(report, new ReportVehiclesRequest(List.of())),
                "Only a draft is edited");
    }

    /** Tener el permiso no basta: quien figura en un equipo escribe los partes de sus equipos. */
    @Test
    void whoeverIsInAConstructionTeamWritesOnlyTheReportsOfTheirTeams() {
        long ep = randomId();
        String foreman = "encargado." + UUID.randomUUID().toString().substring(0, 8);
        UUID own = constructionTeam(ep, foreman);
        UUID foreign = constructionTeam(ep);

        try {
            actAs(foreman, SecurityRoles.PRODUCTION_WRITE);
            UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, own, ep, null, "Parada por lluvia")).id();
            ScopeDeniedException denied = assertThrows(ScopeDeniedException.class,
                    () -> reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, foreign, ep, null, null)));
            assertTrue(denied.getMessage().contains(teams.findById(foreign).code()));
            assertEquals(foreman, reports.submit(report).submittedBy());

            // Otro usuario del mismo permiso que no figura en ningun equipo no tiene limite.
            actAs("oficina.tecnica", SecurityRoles.PRODUCTION_WRITE);
            UUID byOffice = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, foreign, ep, null, null)).id();

            // El encargado no toca el parte de otro equipo; quien supervisa, si.
            actAs(foreman.toUpperCase(), SecurityRoles.PRODUCTION_WRITE);
            assertThrows(ScopeDeniedException.class, () -> reports.delete(byOffice), "The username is compared without case");
            assertEquals(byOffice, reports.findById(byOffice).id(), "Reading is never limited");
            actAs(foreman, SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_SUPERVISE);
            reports.delete(byOffice);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** Un hito se cuenta una vez: la actividad que llega al 100 % en una via y en su paquete. */
    @Test
    void anActivityThatReachesItsWholeTrackAndPackageIsAMilestoneOnce() {
        long ep = randomId();
        long track = randomId();
        long otherTrack = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> profiles = profilesWithFoundation(track, ep, 2);
        List<UUID> others = profilesWithFoundation(otherTrack, ep, 1);
        UUID first = reports.create(new DailyReportRequest(LocalDate.now().minusDays(2), WorkShift.DAY, team, ep, null, null)).id();
        add(first, "SETTING_OUT", profiles.get(0));
        reports.submit(first);
        assertTrue(milestonesOf(ep).isEmpty(), "Half the track");

        UUID second = reports.create(new DailyReportRequest(LocalDate.now().minusDays(1), WorkShift.DAY, team, ep, null, null)).id();
        add(second, "SETTING_OUT", profiles.get(1));
        reports.submit(second);

        List<DomainEvent> reached = milestonesOf(ep);
        assertEquals(1, reached.size(), "The track is finished, the package is not");
        assertEquals("TRACK", reached.getFirst().values().get("scope"));
        assertEquals(track, reached.getFirst().values().get("trackId"));
        assertEquals("track-" + track + "-SETTING_OUT", reached.getFirst().entityId());
        assertEquals("SETTING_OUT", ((Map<?, ?>) reached.getFirst().values().get("activity")).get("code"));
        assertEquals(reports.findById(second).code(), reached.getFirst().values().get("reportCode"));

        UUID third = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        add(third, "SETTING_OUT", others.getFirst());
        reports.submit(third);

        List<String> scopes = milestonesOf(ep).stream().map(event -> event.values().get("scope").toString()).toList();
        assertEquals(List.of("TRACK", "TRACK", "PACKAGE"), scopes, "The other track and, with it, the whole package");

        // Rechazar y volver a enviar no lo cuenta dos veces.
        actAsSupervisor();
        try {
            reports.reject(third, "revisar");
        } finally {
            SecurityContextHolder.clearContext();
        }
        reports.submit(third);
        assertEquals(3, milestonesOf(ep).size());
    }

    /** Dos partes enviados a la vez que completan entre los dos una via: el hito sale, y una vez. */
    @Test
    void twoReportsSubmittedAtOnceThatFinishATrackBetweenThemReachTheMilestone() throws Exception {
        long ep = randomId();
        long track = randomId();
        UUID one = constructionTeam(ep);
        UUID other = constructionTeam(ep);
        List<UUID> profiles = profilesWithFoundation(track, ep, 2);
        UUID first = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, one, ep, null, null)).id();
        UUID second = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, other, ep, null, null)).id();
        add(first, "SETTING_OUT", profiles.get(0));
        add(second, "SETTING_OUT", profiles.get(1));

        List<Throwable> failures = runAtOnce(() -> reports.submit(first), () -> reports.submit(second));

        assertTrue(failures.isEmpty(), failures.toString());
        List<String> scopes = milestonesOf(ep).stream().map(event -> event.values().get("scope").toString()).sorted().toList();
        assertEquals(List.of("PACKAGE", "TRACK"), scopes, "Each saw the other as a draft without the turn");
    }

    /** Lo previsto es lineal entre el inicio y el fin de la actividad en el paquete, y el panel dice como va. */
    @Test
    void theProgressIsComparedWithWhatWasPlannedForToday() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> profiles = profilesWithFoundation(track, ep, 4);
        LocalDate today = LocalDate.now();

        TargetResponse target = targets.put(ep, "setting_out", new TargetRequest(today.minusDays(9), today.plusDays(10), null));
        assertEquals("SETTING_OUT", target.activityCode());
        assertEquals(1, targets.findAll(ep).size());
        assertThrows(ValidationException.class, () -> targets.put(ep, "SETTING_OUT", new TargetRequest(today, today.minusDays(1), null)));
        assertThrows(StaleVersionException.class,
                () -> targets.put(ep, "SETTING_OUT", new TargetRequest(today, today, target.version() + 5)));

        ActivityProgressResponse nothingDone = activity(progress.summary(ep), "SETTING_OUT");
        assertEquals(0, new BigDecimal("0.5").compareTo(nothingDone.plannedRatio()), "Ten of twenty days");
        assertEquals(PlannedProgress.Status.BEHIND, nothingDone.status());
        assertNull(activity(progress.summary(ep), "POLE_ERECTION").status(), "Without a target there is nothing to compare with");

        UUID report = reports.create(new DailyReportRequest(today, WorkShift.DAY, team, ep, null, null)).id();
        reports.addEntries(report, new ProgressEntriesRequest("SETTING_OUT", profiles.subList(0, 2), null, null, null));
        reports.submit(report);
        ProgressSummaryResponse half = progress.summary(ep);
        assertEquals(PlannedProgress.Status.ON_TRACK, activity(half, "SETTING_OUT").status());
        assertEquals(today, half.asOf());
        assertNotNull(half.ratio());
        assertEquals(0, new BigDecimal("0.5").compareTo(half.plannedRatio()));

        TargetResponse earlier = targets.put(ep, "SETTING_OUT", new TargetRequest(today.plusDays(1), today.plusDays(20), target.version()));
        assertEquals(PlannedProgress.Status.AHEAD, activity(progress.summary(ep), "SETTING_OUT").status(), "It has not even started");
        assertEquals(target.id(), earlier.id(), "Replaced, not duplicated");

        targets.delete(ep, "SETTING_OUT");
        assertTrue(targets.findAll(ep).isEmpty());
        assertThrows(NotFoundException.class, () -> targets.delete(ep, "SETTING_OUT"));
    }

    /**
     * El panel cuenta lo mismo que el resumen, y ademas cuando: la curva va de la vispera del primer dia al ultimo
     * previsto, lo puesto a mano cuenta desde el principio y no es de ningun mes, y los partes y las horas son los del
     * periodo.
     */
    @Test
    void theDashboardSaysTheProgressOfTheSummaryAndWhenEachThingWasDone() {
        long ep = randomId();
        long track = randomId();
        long other = randomId();
        handle(CONFIGURATION, event("execution-package", ep, "updated", Map.of("id", ep, "name", "EP6")), 1L);
        handle(CONFIGURATION, event("track", track, "updated", Map.of("id", track, "name", "TRACK 2")), 1L);
        handle(CONFIGURATION, event("track", other, "updated", Map.of("id", other, "name", "TRACK 10")), 1L);
        UUID team = constructionTeam(ep);
        List<UUID> poles = profilesWithFoundation(track, ep, 4);
        List<UUID> others = profilesWithFoundation(other, ep, 2);
        WireRunResponse run = wireRuns.create(new WireRunRequest("C-01", track, new BigDecimal("0"), new BigDecimal("1000"), null, null));
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        targets.put(ep, "SETTING_OUT", new TargetRequest(today.minusDays(19), today.plusDays(20), null));

        UUID first = reports.create(new DailyReportRequest(today.minusDays(10), WorkShift.DAY, team, ep, null, null)).id();
        add(first, "SETTING_OUT", poles.get(0));
        add(first, "SETTING_OUT", others.get(0));
        reports.submit(first);
        UUID second = reports.create(new DailyReportRequest(today.minusDays(3), WorkShift.DAY, team, ep, null, null)).id();
        add(second, "SETTING_OUT", poles.get(1));
        reports.addEntries(second, new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("400.5"), null));
        reports.submit(second);
        reports.approve(second);
        add(reports.create(new DailyReportRequest(today, WorkShift.DAY, team, ep, null, null)).id(), "SETTING_OUT", poles.get(2));
        markings.mark(marking(ep, List.of(other), "SETTING_OUT").elements(others.get(1)).build());

        ProductionDashboardResponse panel = dashboard.dashboard(ep, null, null, null);

        assertEquals(List.of(today.minusDays(19), today.plusDays(20), today), List.of(panel.from(), panel.to(), panel.asOf()), "The whole works");
        assertEquals("EP6", panel.executionPackageName());
        ProgressSummaryResponse summary = progress.summary(ep);
        assertEquals(summary.ratio(), panel.progress().ratio());
        assertEquals(summary.plannedRatio(), panel.progress().plannedRatio());
        for (ProductionDashboardResponse.ActivityProgress counted : panel.activities()) {
            assertEquals(0, activity(summary, counted.code()).done().compareTo(counted.done()), counted.code());
            assertEquals(activity(summary, counted.code()).ratio(), counted.progress().ratio(), counted.code());
        }

        ProductionDashboardResponse.ActivityProgress settingOut = activity(panel, "SETTING_OUT");
        assertEquals("4 of 6, 1 by hand", "%s of %s, %s by hand".formatted(settingOut.done().intValueExact(), settingOut.total().intValueExact(),
                settingOut.undated().intValueExact()));
        assertEquals(0, new BigDecimal("0.5").compareTo(settingOut.progress().plannedRatio()), "Twenty of forty days");
        assertEquals(0, new BigDecimal("0.1667").compareTo(settingOut.progress().gap()));
        assertEquals(ActivitySituation.AHEAD, settingOut.situation());
        assertEquals(0, new BigDecimal("3").compareTo(sumOf(settingOut, ProductionDashboardResponse.MonthlyWork::done)), "What was marked by hand is of no month");
        assertEquals(0, new BigDecimal("3").compareTo(sumOf(settingOut, ProductionDashboardResponse.MonthlyWork::planned)), "Half of six by today");
        assertEquals(ActivitySituation.UNPLANNED, activity(panel, "MESSENGER_STRINGING").situation());
        assertNull(activity(panel, "MESSENGER_STRINGING").months().getFirst().planned());
        assertEquals(panel.activities().size(), panel.situations().stream().mapToLong(ProductionDashboardResponse.SituationCount::activities).sum());

        // La curva: la vispera solo esta lo puesto a mano, hoy lo de hoy, y de lo que viene solo lo previsto.
        ProductionDashboardResponse.CurvePoint eve = panel.curve().getFirst();
        assertEquals(today.minusDays(20), eve.date());
        assertTrue(eve.ratio().signum() > 0 && eve.ratio().compareTo(panel.progress().ratio()) < 0, eve.toString());
        assertEquals(0, eve.plannedRatio().signum());
        assertEquals(panel.progress().ratio(), panel.curve().stream().filter(point -> point.date().equals(today)).findFirst().orElseThrow().ratio());
        assertNull(panel.curve().getLast().ratio(), "It has not happened yet");
        assertEquals(0, BigDecimal.ONE.compareTo(panel.curve().getLast().plannedRatio()));
        assertEquals(11, panel.pace().days(), "Since the first report, not ninety");
        assertTrue(panel.pace().ratioPerMonth().signum() > 0);
        assertTrue(panel.pace().expectedEnd().isAfter(today));
        assertEquals(today.plusDays(20), panel.plannedEnd());

        assertEquals(List.of("EP6"), panel.byPackage().stream().map(ProductionDashboardResponse.PlaceProgress::executionPackageName).toList());
        assertEquals(List.of("TRACK 2", "TRACK 10"), panel.byTrack().stream().map(ProductionDashboardResponse.PlaceProgress::trackName).toList(),
                "As a person would sort them");
        assertEquals(progress.byTrack(ep).stream().filter(row -> row.trackId().equals(track)).findFirst().orElseThrow().ratio(),
                panel.byTrack().getFirst().progress().ratio());
        assertEquals(WorkStage.FOUNDATION, panel.byStage().getFirst().stage());

        assertEquals("3 reports: 1 draft, 1 submitted, 1 approved", "%d reports: %d draft, %d submitted, %d approved".formatted(
                panel.reports().total(), panel.reports().draft(), panel.reports().submitted(), panel.reports().approved()));
        assertEquals(new BigDecimal("80.00"), panel.reports().personHours(), "Two days of five people; the draft does not count");
        assertEquals(List.of(2L), panel.teams().stream().map(ProductionDashboardResponse.TeamWork::reports).toList());

        // De una via: lo suyo, los partes que la tocan y de sus horas, la parte de sus lineas.
        ProductionDashboardResponse ofTrack = dashboard.dashboard(null, other, null, null);
        assertEquals("TRACK 10", ofTrack.trackName());
        assertEquals(progress.track(other).ratio(), ofTrack.progress().ratio());
        assertEquals(0, new BigDecimal("0.5").compareTo(ofTrack.progress().plannedRatio()), "The target of its package");
        assertEquals(1, ofTrack.reports().total());
        assertEquals(new BigDecimal("20.00"), ofTrack.reports().personHours(), "One of the two entries of a report of forty hours");
    }

    /** Un periodo que ya acabo se cuenta a su ultimo dia, y el que no se entiende se dice. */
    @Test
    void theDashboardOfAPeriodCountsWhatWasDoneByItsLastDay() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> poles = profilesWithFoundation(track, ep, 4);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (int index = 0; index < 3; index++) {
            UUID report = reports.create(new DailyReportRequest(today.minusDays(40L - 20L * index), WorkShift.DAY, team, ep, null, null)).id();
            add(report, "SETTING_OUT", poles.get(index));
            reports.submit(report);
        }

        ProductionDashboardResponse panel = dashboard.dashboard(ep, null, today.minusDays(30), today.minusDays(10));

        assertEquals(today.minusDays(10), panel.asOf());
        ProductionDashboardResponse.ActivityProgress settingOut = activity(panel, "SETTING_OUT");
        assertEquals(0, new BigDecimal("2").compareTo(settingOut.done()), "The one of today came later");
        assertEquals(0, BigDecimal.ONE.compareTo(sumOf(settingOut, ProductionDashboardResponse.MonthlyWork::done)), "And one was before");
        assertEquals(1, panel.reports().submitted());
        assertNull(panel.progress().plannedRatio());
        assertNull(panel.progress().gap());
        assertNull(panel.plannedEnd());
        assertTrue(panel.curve().stream().allMatch(point -> point.ratio() != null && point.plannedRatio() == null), "It is over, and nothing was planned");

        assertThrows(ValidationException.class, () -> dashboard.dashboard(ep, null, today, today.minusDays(1)));
        assertThrows(ValidationException.class, () -> dashboard.dashboard(ep, null, today.minusYears(11), today));

        // Un parte con la fecha adelantada cuenta ya, como en el resumen.
        UUID early = reports.create(new DailyReportRequest(today.plusDays(5), WorkShift.DAY, team, ep, null, null)).id();
        add(early, "SETTING_OUT", poles.get(3));
        reports.submit(early);
        assertEquals(progress.summary(ep).ratio(), dashboard.dashboard(ep, null, null, null).progress().ratio());
    }

    @Test
    void theDashboardOfSomethingWithNothingToDoIsEmptyAndDoesNotFail() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        ProductionDashboardResponse panel = dashboard.dashboard(randomId(), null, null, null);

        assertEquals(List.of(today, today, today), List.of(panel.from(), panel.to(), panel.asOf()));
        assertNull(panel.executionPackageName());
        assertEquals(new ProductionDashboardResponse.Progress(null, null, null, null), panel.progress());
        assertNull(panel.pace());
        assertEquals(List.of(), panel.activities());
        assertEquals(List.of(), panel.byTrack());
        assertEquals(List.of(), panel.teams());
        assertEquals(2, panel.curve().size());
        assertTrue(panel.situations().stream().allMatch(situation -> situation.activities() == 0));
        assertEquals(new BigDecimal("0.00"), panel.reports().personHours());
    }

    /** El nombre de un paquete y el de una via son los de su ultimo evento, y no se olvidan al borrarlos. */
    @Test
    void theNamesOfPackagesAndTracksAreTheOnesOfTheirLastEvent() throws IOException {
        handle(CONFIGURATION, masterDataExample("execution-package"), null);
        handle(CONFIGURATION, masterDataExample("track"), null);
        assertEquals("EP5", names.findAll(InfrastructureNameRepository.Kind.EXECUTION_PACKAGE).get(5L));
        assertEquals(masterDataExample("track").values().get("name"),
                names.findAll(InfrastructureNameRepository.Kind.TRACK).get(id(masterDataExample("track"))));

        long track = randomId();
        handle(CONFIGURATION, event("track", track, "created", Map.of("id", track, "name", "VIA 3")), 10L);
        handle(CONFIGURATION, event("track", track, "updated", Map.of("id", track, "name", "VIA 1")), 9L);
        assertEquals("VIA 3", names.findAll(InfrastructureNameRepository.Kind.TRACK).get(track), "An older event says nothing");
        handle(CONFIGURATION, event("track", track, "updated", Map.of("id", track, "name", "VIA 3 BIS")), 11L);
        handle(CONFIGURATION, event("track", track, "updated", Map.of("id", track)), 12L);
        handle(CONFIGURATION, event("track", track, "deleted", Map.of("id", track, "name", "VIA 3 BIS")), 13L);
        assertEquals("VIA 3 BIS", names.findAll(InfrastructureNameRepository.Kind.TRACK).get(track));
    }

    /** El total pondera cada actividad por su peso, por via y por paquete; lo retirado en el origen deja de contar. */
    @Test
    void theTotalWeighsEachActivityAndWhatIsRemovedAtTheSourceStopsCounting() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        long kept = randomId();
        long removed = randomId();
        handle(CONFIGURATION, profile(kept, "P-KEPT", track, ep, "10", 1, Map.of()), 1L);
        handle(CONFIGURATION, profile(removed, "P-REMOVED", track, ep, "20", 2, Map.of()), 2L);
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        add(report, "SETTING_OUT", element(WorkElementType.PROFILE, kept).getId());
        add(report, "SETTING_OUT", element(WorkElementType.PROFILE, removed).getId());
        reports.submit(report);

        // Replanteo (peso 1) entero, izado (4), vestido (3) y puesta a tierra (1) sin empezar: 1 de 9.
        TrackProgressSummaryResponse summary = progress.byTrack(ep).stream().filter(row -> row.trackId().equals(track)).findFirst().orElseThrow();
        assertEquals(ep, summary.executionPackageId());
        assertEquals(0, new BigDecimal("0.1111").compareTo(summary.ratio()));
        assertEquals(0, new BigDecimal("0.1111").compareTo(progress.summary(ep).ratio()));
        assertEquals(List.of("SETTING_OUT", "POLE_ERECTION", "POLE_DRESSING", "EARTHING"),
                summary.activities().stream().map(count -> count.activityCode()).toList(), "Only what has something to do on the track");

        handle(CONFIGURATION, new IncomingEvent("profile", String.valueOf(removed), "deleted",
                profileValues(removed, "P-REMOVED", track, ep, "20", 2, Map.of())), 3L);

        ActivityProgressResponse settingOut = activity(progress.summary(ep), "SETTING_OUT");
        assertEquals(0, BigDecimal.ONE.compareTo(settingOut.total()), "The removed one is out of the total");
        assertEquals(0, BigDecimal.ONE.compareTo(settingOut.done()));
        TrackProgressResponse strip = progress.track(track);
        TrackProgressResponse.Element gone = strip.elements().stream().filter(element -> element.code().equals("P-REMOVED")).findFirst().orElseThrow();
        assertFalse(gone.enabled(), "Shown, because something was recorded on it");
        assertEquals(TrackProgressResponse.CellState.DONE, gone.cells().get("SETTING_OUT").state());
        assertEquals(2, reports.findById(report).entries().size(), "What was recorded is not deleted");
        assertFalse(reports.findById(report).entries().stream().filter(entry -> entry.element().code().equals("P-REMOVED")).findFirst()
                .orElseThrow().element().enabled());
    }

    /**
     * El mapa de una via llega dibujable: cada poste con como esta su cimentacion, el poste y sus mensulas, cada
     * vano con el tendido del canton que lo cubre, cada equipo en su sitio y cada canton con su carril. Lo de un
     * borrador se dice, pero no cuenta.
     */
    @Test
    void theMapOfATrackSaysHowEachPartOfEachPoleEachSpanAndEachWireRunIs() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        long[] sources = {randomId(), randomId(), randomId(), randomId()};
        List<UUID> poles = new ArrayList<>();
        for (int index = 0; index < sources.length; index++) {
            handle(CONFIGURATION, profile(sources[index], "P-" + (index + 1), track, ep, String.valueOf((index + 1) * 50), index + 1,
                    Map.of("foundation", Map.of("id", 1, "code", "M1"))), null);
            poles.add(element(WorkElementType.PROFILE, sources[index]).getId());
        }
        long cantilever = randomId();
        long second = cantilever + 1;
        long disconnector = randomId();
        long insulator = randomId();
        handle(CONFIGURATION, cantilever(cantilever, "C1", sources[1], track, "100", "updated"), null);
        handle(CONFIGURATION, cantilever(second, "C2", sources[1], track, "100", "updated"), null);
        handle(CONFIGURATION, event("disconnector", disconnector, "updated", Map.of("id", disconnector, "name", "S-1",
                "profile", Map.of("id", sources[2]))), null);
        handle(CONFIGURATION, event("section-insulator", insulator, "updated", Map.of("id", insulator, "name", "SI-1", "kp", 125,
                "enabled", true, "track", Map.of("id", track))), null);
        WireRunResponse first = wireRuns.create(new WireRunRequest("C-01", track, new BigDecimal("50"), new BigDecimal("150"), null, null));
        wireRuns.create(new WireRunRequest("C-02", track, new BigDecimal("140"), new BigDecimal("200"), null, null));

        UUID submitted = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        for (String code : List.of("SETTING_OUT", "FOUNDATION_EXCAVATION", "FOUNDATION_CONCRETE")) {
            add(submitted, code, poles.get(0));
        }
        add(submitted, "SETTING_OUT", poles.get(1));
        add(submitted, "CANTILEVER_PREASSEMBLY", element(WorkElementType.CANTILEVER, second).getId());
        List<String> wiring = activities.findAll().stream().filter(activity -> activity.wireSystems().contains(WireSystem.FLEXIBLE))
                .map(ActivityResponse::code).toList();
        for (String code : wiring) {
            reports.addEntries(submitted, new ProgressEntriesRequest(code, null, first.id(), new BigDecimal("100"), null));
        }
        reports.submit(submitted);
        UUID draft = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, null, null)).id();
        add(draft, "POLE_ERECTION", poles.get(0));
        add(draft, "DISCONNECTORS", element(WorkElementType.DISCONNECTOR, disconnector).getId());

        TrackMapResponse map = progress.map(track);

        assertEquals(ep, map.executionPackageId());
        assertEquals(0, progress.track(track).ratio().compareTo(map.ratio()), "The same weighted total as the strip");
        assertEquals(poles, map.poles().stream().map(TrackMapResponse.Pole::id).toList(), "In the physical order");

        TrackMapResponse.Pole one = map.poles().get(0);
        TrackMapResponse.Part foundation = one.parts().get(WorkStage.FOUNDATION);
        assertEquals(TrackMapLayout.State.DONE, foundation.state());
        assertEquals(3, foundation.total());
        assertEquals(3, foundation.done());
        assertTrue(foundation.pending().isEmpty());
        TrackMapResponse.Part mast = one.parts().get(WorkStage.POLE);
        assertEquals(TrackMapLayout.State.IN_PROGRESS, mast.state(), "Its erection is in a draft: started, not counted");
        assertEquals(0, mast.done());
        assertEquals(1, mast.draft());
        assertTrue(mast.pending().contains("Izado de poste"));
        assertEquals(TrackMapLayout.State.IN_PROGRESS, one.state());
        assertFalse(one.parts().containsKey(WorkStage.CANTILEVER), "A pole without cantilevers has no such part");
        assertEquals(0, one.cantilevers());

        TrackMapResponse.Pole two = map.poles().get(1);
        assertEquals(1, two.parts().get(WorkStage.FOUNDATION).done());
        assertEquals(TrackMapLayout.State.IN_PROGRESS, two.parts().get(WorkStage.FOUNDATION).state());
        // Un poste con doble mensula: la suma de las dos en su parte, y cada una con lo suyo, en su orden.
        assertEquals(2, two.cantilevers());
        assertEquals(TrackMapLayout.State.IN_PROGRESS, two.parts().get(WorkStage.CANTILEVER).state());
        assertEquals(6, two.parts().get(WorkStage.CANTILEVER).total(), "Built in the workshop, mounted and adjusted, each of the two");
        assertEquals(1, two.parts().get(WorkStage.CANTILEVER).done());
        assertEquals(List.of("C1", "C2"), two.cantileverParts().stream().map(TrackMapResponse.Cantilever::code).toList());
        assertEquals(TrackMapLayout.State.PENDING, two.cantileverParts().get(0).part().state());
        assertEquals(3, two.cantileverParts().get(0).part().total());
        assertEquals(TrackMapLayout.State.IN_PROGRESS, two.cantileverParts().get(1).part().state());
        assertEquals(1, two.cantileverParts().get(1).part().done());
        assertTrue(one.cantileverParts().isEmpty());
        assertEquals(TrackMapLayout.State.PENDING, map.poles().get(2).state());
        assertFalse(one.anchorage());

        // Los vanos: 50 m cada uno; los dos primeros los cubre el canton tendido, el tercero el que no se ha empezado.
        assertEquals(3, map.spans().size());
        assertEquals(0, new BigDecimal("50").compareTo(map.spans().get(0).lengthM()));
        assertEquals(TrackMapLayout.State.DONE, map.spans().get(0).state());
        assertEquals(List.of("C-01"), map.spans().get(1).wireRuns());
        assertEquals(TrackMapLayout.State.PENDING, map.spans().get(2).state());
        assertEquals(List.of("C-02"), map.spans().get(2).wireRuns());

        TrackMapResponse.WireRun strung = map.wireRuns().get(0);
        assertEquals("C-01", strung.code());
        assertEquals(TrackMapLayout.State.DONE, strung.state());
        assertEquals(0, BigDecimal.ONE.compareTo(strung.ratio()));
        assertEquals(0, BigDecimal.ZERO.compareTo(strung.startPosition()));
        assertEquals(0, new BigDecimal("2").compareTo(strung.endPosition()));
        assertEquals(0, strung.lane());
        assertEquals(wiring, strung.activities().stream().map(TrackMapResponse.WireActivity::code).toList());
        assertEquals(1, strung.segments().size(), "Strung whole: one piece from end to end");
        assertEquals(TrackMapLayout.State.DONE, strung.segments().getFirst().state());
        assertEquals(0, new BigDecimal("2").compareTo(strung.segments().getFirst().endPosition()));
        TrackMapResponse.WireRun next = map.wireRuns().get(1);
        assertEquals(TrackMapLayout.State.PENDING, next.state());
        assertEquals(0, new BigDecimal("1.8").compareTo(next.startPosition()), "140 is four fifths of the way from 100 to 150");
        assertEquals(1, next.lane(), "It overlaps the first one: another lane");

        TrackMapResponse.Device onPole = map.devices().stream().filter(device -> device.type() == WorkElementType.DISCONNECTOR).findFirst().orElseThrow();
        assertEquals(poles.get(2), onPole.poleId());
        assertEquals(0, new BigDecimal("2").compareTo(onPole.position()));
        assertEquals(TrackMapLayout.State.IN_PROGRESS, onPole.part().state());
        assertEquals(1, onPole.part().draft());
        TrackMapResponse.Device between = map.devices().stream().filter(device -> device.type() == WorkElementType.SECTION_INSULATOR).findFirst().orElseThrow();
        assertNull(between.poleId());
        assertEquals(0, new BigDecimal("1.5").compareTo(between.position()), "Half way between the second and the third pole");
        assertEquals(TrackMapLayout.State.PENDING, between.part().state());

        // Replanteo (peso 1) en 2 de 4, excavacion (3) y hormigonado (4) en 1 de 4: (0,5 + 0,75 + 1) / 8.
        Map<WorkStage, TrackMapResponse.Stage> stages = map.stages().stream()
                .collect(Collectors.toMap(TrackMapResponse.Stage::stage, Function.identity()));
        assertEquals(0, new BigDecimal("0.2813").compareTo(stages.get(WorkStage.FOUNDATION).ratio()));
        assertEquals(TrackMapLayout.State.IN_PROGRESS, stages.get(WorkStage.FOUNDATION).state());
        assertEquals(0, new BigDecimal("0.625").compareTo(stages.get(WorkStage.WIRING).ratio()), "100 of the 160 m of its two wire runs");
        assertEquals(TrackMapLayout.State.PENDING, stages.get(WorkStage.POLE).state(), "A draft does not count");
        assertEquals(TrackMapLayout.State.PENDING, stages.get(WorkStage.EQUIPMENT).state());

        // El panel da lo mismo fase a fase para el paquete entero (aqui, esta via sola), en el orden de la obra, y cada
        // actividad dice su fase.
        ProgressSummaryResponse summary = progress.summary(ep);
        assertEquals(List.of(WorkStage.FOUNDATION, WorkStage.POLE, WorkStage.CANTILEVER, WorkStage.WIRING, WorkStage.EQUIPMENT),
                summary.stages().stream().map(StageProgressResponse::stage).toList());
        StageProgressResponse foundationStage = summary.stages().getFirst();
        assertEquals(0, new BigDecimal("0.2813").compareTo(foundationStage.ratio()), "The same figure as the map of its only track");
        assertEquals(3, foundationStage.activities(), "Setting out, excavation and concrete: no anchor foundation here");
        assertNull(foundationStage.plannedRatio(), "Nothing planned");
        assertNull(foundationStage.status());
        assertEquals(0, new BigDecimal("0.625").compareTo(summary.stages().get(3).ratio()));
        assertEquals(WorkStage.WIRING, activity(summary, "DROPPERS").stage());
        assertEquals(WorkStage.FOUNDATION, activity(summary, "SETTING_OUT").stage());

        // Lo retirado en el origen sin nada registrado deja de dibujarse, y con ello su vano.
        handle(CONFIGURATION, new IncomingEvent("profile", String.valueOf(sources[3]), "deleted",
                profileValues(sources[3], "P-4", track, ep, "200", 4, Map.of())), null);
        TrackMapResponse shorter = progress.map(track);
        assertEquals(3, shorter.poles().size());
        assertEquals(2, shorter.spans().size());

        // Las vias de una estacion: las que tienen en ella algun perfil.
        long station = randomId();
        long other = randomId();
        long inStation = randomId();
        Map<String, Object> values = profileValues(inStation, "Q-1", other, ep, "10", 1, Map.of());
        // Tambien la via que la tiene en segundo lugar: se guardan todas las de la via, no solo la primera.
        long firstStation = randomId();
        ((Map<String, Object>) values.get("track")).put("stationIds", List.of(firstStation, station));
        handle(CONFIGURATION, new IncomingEvent("profile", String.valueOf(inStation), "updated", values), null);
        assertEquals(List.of(other), progress.byTrack(ep, station).stream().map(TrackProgressSummaryResponse::trackId).toList());
        assertEquals(List.of(other), progress.byTrack(ep, firstStation).stream().map(TrackProgressSummaryResponse::trackId).toList());
        // Una via que deja de pasar por una estacion deja de salir en ella.
        ((Map<String, Object>) values.get("track")).put("stationIds", List.of(station));
        handle(CONFIGURATION, new IncomingEvent("profile", String.valueOf(inStation), "updated", values), null);
        assertTrue(progress.byTrack(ep, firstStation).isEmpty());
        assertEquals(List.of(other), progress.byTrack(ep, station).stream().map(TrackProgressSummaryResponse::trackId).toList());
        assertTrue(progress.byTrack(ep, null).stream().map(TrackProgressSummaryResponse::trackId).toList().containsAll(List.of(track, other)));
        assertTrue(progress.byTrack(ep, randomId()).isEmpty());

        TrackMapResponse empty = progress.map(randomId());
        assertNull(empty.ratio(), "Nothing to build");
        assertTrue(empty.poles().isEmpty() && empty.spans().isEmpty() && empty.devices().isEmpty() && empty.wireRuns().isEmpty()
                && empty.stages().isEmpty());
        assertEquals(WorkStage.FOUNDATION, activities.findByCode("SETTING_OUT").stage());
        assertEquals(WorkStage.POLE, activities.findByCode("TENSIONING_DEVICES").stage());
        assertEquals(WorkStage.WIRING, activities.findByCode("FINAL_CHECK").stage());
    }

    /**
     * Una linea sobre un canton puede decir entre que KP se tendio: sus metros son entonces esa distancia, y el mapa
     * sabe que vanos estan tendidos (los que esos tramos cubren enteros en todas las actividades), cuales empezados y
     * cuales sin tocar, y por donde va lo tendido de cada canton.
     */
    @Test
    void aStretchBetweenTwoKpSaysWhichSpansOfTheWireRunAreStrung() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> poles = profilesWithFoundation(track, ep, 4);
        WireRunResponse run = wireRuns.create(new WireRunRequest("C-01", track, new BigDecimal("50"), new BigDecimal("200"), null, null));
        List<String> wiring = activities.findAll().stream().filter(activity -> activity.wireSystems().contains(WireSystem.FLEXIBLE))
                .map(ActivityResponse::code).toList();
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();

        ProgressEntryResponse first = reports.addEntries(report, new ProgressEntriesRequest(wiring.getFirst(), null, run.id(), null, null,
                new BigDecimal("100"), new BigDecimal("50"))).getFirst();
        assertEquals(0, new BigDecimal("50").compareTo(first.quantity()), "Without metres, the distance between its two kp");
        assertEquals(0, new BigDecimal("100").compareTo(first.fromKp()));
        assertEquals(0, new BigDecimal("50").compareTo(first.toKp()));
        for (String code : wiring.subList(1, wiring.size())) {
            reports.addEntries(report, new ProgressEntriesRequest(code, null, run.id(), null, null, new BigDecimal("50"), new BigDecimal("100")));
        }

        assertThrows(ValidationException.class, () -> reports.addEntries(report, new ProgressEntriesRequest(wiring.getFirst(), null, run.id(),
                BigDecimal.TEN, null, new BigDecimal("100"), null)), "One kp alone");
        assertThrows(ValidationException.class, () -> reports.addEntries(report, new ProgressEntriesRequest(wiring.getFirst(), null, run.id(),
                null, null, new BigDecimal("100"), new BigDecimal("100"))), "The same kp twice");
        assertThrows(ProgressRuleException.class, () -> reports.addEntries(report, new ProgressEntriesRequest(wiring.getFirst(), null, run.id(),
                null, null, new BigDecimal("150"), new BigDecimal("230"))), "Past the end of the wire run");
        assertThrows(ValidationException.class, () -> reports.addEntries(report, new ProgressEntriesRequest("SETTING_OUT", poles.subList(0, 1),
                null, null, null, new BigDecimal("50"), new BigDecimal("100"))), "A stretch on an element");
        assertEquals(wiring.size(), reports.findById(report).entries().size(), "Nothing of what was refused was kept");

        // En borrador el primer vano esta empezado; enviado, tendido. Los otros dos, sin tocar.
        assertEquals(List.of(TrackMapLayout.State.IN_PROGRESS, TrackMapLayout.State.PENDING, TrackMapLayout.State.PENDING),
                progress.map(track).spans().stream().map(TrackMapResponse.Span::state).toList());
        reports.submit(report);
        assertEquals(List.of(TrackMapLayout.State.DONE, TrackMapLayout.State.PENDING, TrackMapLayout.State.PENDING),
                progress.map(track).spans().stream().map(TrackMapResponse.Span::state).toList());
        assertEquals(TrackMapLayout.State.IN_PROGRESS, progress.map(track).wireRuns().getFirst().state());

        // Un tramo que solo pisa el segundo vano lo empieza; unos metros sin decir donde empiezan el que queda.
        UUID night = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, null, null)).id();
        reports.addEntries(night, new ProgressEntriesRequest(wiring.getFirst(), null, run.id(), null, null, new BigDecimal("100"),
                new BigDecimal("130")));
        assertEquals(List.of(TrackMapLayout.State.DONE, TrackMapLayout.State.IN_PROGRESS, TrackMapLayout.State.PENDING),
                progress.map(track).spans().stream().map(TrackMapResponse.Span::state).toList());
        List<TrackMapResponse.Segment> located = progress.map(track).wireRuns().getFirst().segments();
        assertEquals(List.of(TrackMapLayout.State.DONE, TrackMapLayout.State.IN_PROGRESS), located.stream().map(TrackMapResponse.Segment::state).toList());
        assertEquals(0, new BigDecimal("100").compareTo(located.get(0).toKp()));
        assertEquals(0, BigDecimal.ZERO.compareTo(located.get(0).startPosition()));
        assertEquals(0, BigDecimal.ONE.compareTo(located.get(0).endPosition()));
        assertEquals(0, new BigDecimal("1.6").compareTo(located.get(1).endPosition()), "130 is three fifths of the second span");
        assertTrue(located.stream().noneMatch(TrackMapResponse.Segment::assumed), "Every line said where");

        // Unos metros sin decir donde se suponen a continuacion de lo que esa actividad ya tiene: el tercer vano sigue sin tocar.
        reports.addEntries(night, new ProgressEntriesRequest(wiring.get(1), null, run.id(), BigDecimal.TEN, null));
        assertEquals(List.of(TrackMapLayout.State.DONE, TrackMapLayout.State.IN_PROGRESS, TrackMapLayout.State.PENDING),
                progress.map(track).spans().stream().map(TrackMapResponse.Span::state).toList());
        List<TrackMapResponse.Segment> mixed = progress.map(track).wireRuns().getFirst().segments();
        assertEquals(3, mixed.size());
        assertEquals(0, new BigDecimal("110").compareTo(mixed.get(1).toKp()));
        assertEquals(List.of(false, true, false), mixed.stream().map(TrackMapResponse.Segment::assumed).toList());
    }

    /**
     * Lo que se registra sobre un canton sin decir entre que KP se supone tendido desde su inicio: el mapa pinta
     * tendidos los vanos que esos metros alcanzan, y no todos «empezados» hasta que el canton acabe.
     */
    @Test
    void metresWithoutAStretchAreTakenFromTheStartOfTheWireRun() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        profilesWithFoundation(track, ep, 4);
        WireRunResponse run = wireRuns.create(new WireRunRequest("C-01", track, new BigDecimal("50"), new BigDecimal("200"), null, null));
        List<String> wiring = activities.findAll().stream().filter(activity -> activity.wireSystems().contains(WireSystem.FLEXIBLE))
                .map(ActivityResponse::code).toList();
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        for (String code : wiring) {
            reports.addEntries(report, new ProgressEntriesRequest(code, null, run.id(), new BigDecimal("100"), null));
        }

        TrackMapResponse draft = progress.map(track);
        assertEquals(List.of(TrackMapLayout.State.IN_PROGRESS, TrackMapLayout.State.IN_PROGRESS, TrackMapLayout.State.PENDING),
                draft.spans().stream().map(TrackMapResponse.Span::state).toList(), "100 m from its start: the third span is not reached");
        reports.submit(report);
        TrackMapResponse map = progress.map(track);
        assertEquals(List.of(TrackMapLayout.State.DONE, TrackMapLayout.State.DONE, TrackMapLayout.State.PENDING),
                map.spans().stream().map(TrackMapResponse.Span::state).toList());
        List<TrackMapResponse.Segment> segments = map.wireRuns().getFirst().segments();
        assertEquals(1, segments.size());
        assertEquals(TrackMapLayout.State.DONE, segments.getFirst().state());
        assertTrue(segments.getFirst().assumed());
        assertEquals(0, new BigDecimal("50").compareTo(segments.getFirst().fromKp()));
        assertEquals(0, new BigDecimal("150").compareTo(segments.getFirst().toKp()));
        assertEquals(0, BigDecimal.ZERO.compareTo(segments.getFirst().startPosition()));
        assertEquals(0, new BigDecimal("2").compareTo(segments.getFirst().endPosition()));
    }

    /**
     * Una obra de metro: catenaria rigida en tunel, tranviaria en superficie, y el feeder y el retorno por tramos
     * propios. Cada tramo dice su sistema y solo le aplican las actividades de ese sistema; un soporte de rigida no
     * lleva poste ni mensula que montar, sino su propio montaje. El avance cuenta solo lo que toca.
     */
    @Test
    void aMetroLineWithRigidAndTramwayCatenaryCountsOnlyWhatAppliesToEachSystem() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        // Dos soportes de rigida en tunel (sin cimentacion) y dos postes en superficie.
        long[] sources = {randomId(), randomId(), randomId(), randomId()};
        for (int index = 0; index < sources.length; index++) {
            Map<String, Object> extras = index < 2
                    ? Map.of("supportType", Map.of("id", 9, "code", "OCR SUPPORT"))
                    : Map.of("supportType", Map.of("id", 3, "code", "SINGLE CANTILEVER"), "foundation", Map.of("id", 1, "code", "M2"));
            handle(CONFIGURATION, profile(sources[index], "R-" + (index + 1), track, ep, String.valueOf(index * 100), index + 1, extras), null);
        }
        long rigidArm = randomId();
        long poleArm = randomId();
        handle(CONFIGURATION, cantilever(rigidArm, "OCR", sources[0], track, "0", "updated"), null);
        handle(CONFIGURATION, cantilever(poleArm, "DELTA", sources[2], track, "200", "updated"), null);
        WorkElement support = element(WorkElementType.PROFILE, sources[0]);
        WorkElement pole = element(WorkElementType.PROFILE, sources[2]);
        assertTrue(support.isRigid());
        assertFalse(pole.isRigid());
        assertTrue(element(WorkElementType.CANTILEVER, rigidArm).isRigid(), "The arm of a rigid support, by its own event");
        assertFalse(element(WorkElementType.CANTILEVER, poleArm).isRigid());
        assertTrue(ProfileMasterDataHandler.isRigidSupport(" ocr support "));
        assertFalse(ProfileMasterDataHandler.isRigidSupport("FLEXIBLE"));
        assertFalse(ProfileMasterDataHandler.isRigidSupport(null));

        WireRunResponse rigid = wireRuns.create(new WireRunRequest("R-01", track, BigDecimal.ZERO, new BigDecimal("100"), null, null, WireSystem.RIGID));
        WireRunResponse tram = wireRuns.create(new WireRunRequest("T-01", track, new BigDecimal("100"), new BigDecimal("300"), null, null, WireSystem.TRAMWAY));
        WireRunResponse feeder = wireRuns.create(new WireRunRequest("F-01", track, BigDecimal.ZERO, new BigDecimal("300"), null, null, WireSystem.FEEDER));
        WireRunResponse back = wireRuns.create(new WireRunRequest("N-01", track, BigDecimal.ZERO, new BigDecimal("150"), null, null, WireSystem.RETURN));
        assertEquals(WireSystem.RIGID, rigid.system());
        assertEquals(WireSystem.FLEXIBLE, wireRuns.create(new WireRunRequest("X-01", randomId(), BigDecimal.ZERO, BigDecimal.TEN, null, null)).system(),
                "Without a system, flexible catenary: what every wire run was");

        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        // Lo que no es de su sistema se rechaza: ni sustentador en la rigida, ni barras en la tranviaria, ni poste en un soporte.
        assertThrows(ValidationException.class, () -> reports.addEntries(report, new ProgressEntriesRequest("MESSENGER_STRINGING", null, rigid.id(),
                BigDecimal.TEN, null)));
        assertThrows(ValidationException.class, () -> reports.addEntries(report, new ProgressEntriesRequest("RIGID_BAR_ASSEMBLY", null, tram.id(),
                BigDecimal.TEN, null)));
        assertThrows(ValidationException.class, () -> reports.addEntries(report, new ProgressEntriesRequest("CONTACT_WIRE_STRINGING", null, feeder.id(),
                BigDecimal.TEN, null)));
        assertThrows(ValidationException.class, () -> add(report, "POLE_ERECTION", support.getId()));
        assertThrows(ValidationException.class, () -> add(report, "RIGID_SUPPORT", pole.getId()));
        assertThrows(ValidationException.class, () -> add(report, "CANTILEVER_ASSEMBLY", element(WorkElementType.CANTILEVER, rigidArm).getId()));

        add(report, "RIGID_SUPPORT", support.getId());
        add(report, "POLE_ERECTION", pole.getId());
        add(report, "CANTILEVER_ASSEMBLY", element(WorkElementType.CANTILEVER, poleArm).getId());
        reports.addEntries(report, new ProgressEntriesRequest("RIGID_BAR_ASSEMBLY", null, rigid.id(), new BigDecimal("100"), null));
        reports.addEntries(report, new ProgressEntriesRequest("CONTACT_WIRE_STRINGING", null, tram.id(), new BigDecimal("50"), null));
        reports.addEntries(report, new ProgressEntriesRequest("FEEDER_CABLE", null, feeder.id(), new BigDecimal("300"), null));
        reports.addEntries(report, new ProgressEntriesRequest("RETURN_CABLE", null, back.id(), new BigDecimal("75"), null));
        reports.submit(report);

        // El avance cuenta cada actividad sobre lo suyo: las barras sobre los 100 m de rigida, el hilo de contacto sobre
        // los 200 m de tranviaria, y el sustentador y el pendolado, sobre nada.
        ProgressSummaryResponse summary = progress.summary(ep);
        assertEquals(0, new BigDecimal("100").compareTo(activity(summary, "RIGID_BAR_ASSEMBLY").total()));
        assertEquals(0, BigDecimal.ONE.compareTo(activity(summary, "RIGID_BAR_ASSEMBLY").ratio()));
        assertEquals(0, new BigDecimal("200").compareTo(activity(summary, "CONTACT_WIRE_STRINGING").total()));
        assertEquals(0, new BigDecimal("0.25").compareTo(activity(summary, "CONTACT_WIRE_STRINGING").ratio()));
        assertEquals(0, BigDecimal.ZERO.compareTo(activity(summary, "MESSENGER_STRINGING").total()));
        assertNull(activity(summary, "MESSENGER_STRINGING").ratio(), "Nothing to string: it does not weigh on the total");
        assertEquals(0, new BigDecimal("300").compareTo(activity(summary, "ADJUSTMENT").total()), "The rigid and the tramway catenary, not the cables");
        assertEquals(0, BigDecimal.ONE.compareTo(activity(summary, "FEEDER_CABLE").ratio()));
        assertEquals(0, new BigDecimal("0.5").compareTo(activity(summary, "RETURN_CABLE").ratio()));
        assertEquals(0, new BigDecimal("2").compareTo(activity(summary, "POLE_ERECTION").total()), "The two poles, not the two rigid supports");
        assertEquals(0, new BigDecimal("2").compareTo(activity(summary, "RIGID_SUPPORT").total()));
        assertEquals(0, BigDecimal.ONE.compareTo(activity(summary, "CANTILEVER_ASSEMBLY").total()), "The arm of the pole, not the one of the rigid support");

        // La tira y el mapa dan a cada tramo solo sus actividades, y el mapa dice de que catenaria es cada vano.
        TrackProgressResponse strip = progress.track(track);
        TrackProgressResponse.WireRun stripRigid = strip.wireRuns().stream().filter(run -> run.code().equals("R-01")).findFirst().orElseThrow();
        assertEquals(WireSystem.RIGID, stripRigid.system());
        assertEquals(Set.of("RIGID_BAR_ASSEMBLY", "RIGID_CONTACT_WIRE", "ADJUSTMENT", "FINAL_CHECK"), stripRigid.metres().keySet());
        TrackProgressResponse.Element stripSupport = strip.elements().stream().filter(row -> row.id().equals(support.getId())).findFirst().orElseThrow();
        assertTrue(stripSupport.cells().containsKey("RIGID_SUPPORT"));
        assertFalse(stripSupport.cells().containsKey("POLE_ERECTION"));

        TrackMapResponse map = progress.map(track);
        assertEquals(List.of(true, true, false, false), map.poles().stream().map(TrackMapResponse.Pole::rigid).toList());
        assertEquals(List.of(WireSystem.RIGID, WireSystem.TRAMWAY, WireSystem.TRAMWAY), map.spans().stream().map(TrackMapResponse.Span::system).toList());
        assertEquals(List.of("R-01"), map.spans().getFirst().wireRuns(), "The feeder and the return run over it are not its catenary");
        TrackMapResponse.WireRun mapTram = map.wireRuns().stream().filter(run -> run.code().equals("T-01")).findFirst().orElseThrow();
        assertEquals(WireSystem.TRAMWAY, mapTram.system());
        assertEquals(List.of("CONTACT_WIRE_STRINGING", "ADJUSTMENT", "FINAL_CHECK"), mapTram.activities().stream().map(TrackMapResponse.WireActivity::code).toList());
        TrackMapResponse.WireRun mapFeeder = map.wireRuns().stream().filter(run -> run.code().equals("F-01")).findFirst().orElseThrow();
        assertEquals(TrackMapLayout.State.DONE, mapFeeder.state());
        assertEquals(List.of("FEEDER_CABLE"), mapFeeder.activities().stream().map(TrackMapResponse.WireActivity::code).toList());

        // El sistema de un tramo cambia mientras no tenga nada registrado; con algo, no.
        assertThrows(ProgressRuleException.class, () -> wireRuns.patch(tram.id(), MergePatch.of(new WireRunUpdateRequest(null, null, null, null, null, null,
                tram.version(), WireSystem.FLEXIBLE))));
        WireRunResponse spare = wireRuns.create(new WireRunRequest("T-02", track, new BigDecimal("300"), new BigDecimal("350"), null, null, WireSystem.TRAMWAY));
        assertEquals(WireSystem.RIGID, wireRuns.patch(spare.id(), MergePatch.of(new WireRunUpdateRequest(null, null, null, null, null, null,
                spare.version(), WireSystem.RIGID))).system());

        // Un apoyo que deja de ser de rigida vuelve a llevar poste, y su mensula con el.
        handle(CONFIGURATION, profile(sources[1], "R-2", track, ep, "100", 2, Map.of("supportType", Map.of("id", 3, "code", "SINGLE CANTILEVER"))), null);
        assertFalse(element(WorkElementType.PROFILE, sources[1]).isRigid());
        handle(CONFIGURATION, profile(sources[0], "R-1", track, ep, "0", 1, Map.of("supportType", Map.of("id", 3, "code", "FLEXIBLE"))), null);
        assertFalse(element(WorkElementType.CANTILEVER, rigidArm).isRigid(), "Its support told its arm");
    }

    @Test
    void theListOfReportsSaysHowMuchEachHasAndThePerformanceOfEachTeam() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> profiles = profilesWithFoundation(track, ep, 3);
        LocalDate today = LocalDate.now();
        UUID yesterday = reports.create(new DailyReportRequest(today.minusDays(1), WorkShift.DAY, team, ep, null, null)).id();
        reports.addEntries(yesterday, new ProgressEntriesRequest("SETTING_OUT", profiles.subList(0, 2), null, null, null));
        reports.submit(yesterday);
        UUID now = reports.create(new DailyReportRequest(today, WorkShift.DAY, team, ep, null, null)).id();
        add(now, "SETTING_OUT", profiles.get(2));
        reports.submit(now);
        UUID draft = reports.create(new DailyReportRequest(today, WorkShift.NIGHT, team, ep, null, null)).id();

        List<DailyReportSummaryResponse> listed = reports.search(null, team, ep, null, null, today.minusDays(1), today,
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "reportDate", "id"))).content();
        assertEquals(3, listed.size());
        DailyReportSummaryResponse first = listed.stream().filter(row -> row.id().equals(yesterday)).findFirst().orElseThrow();
        assertEquals(2, first.entries());
        assertEquals(5, first.people());
        assertEquals(0, new BigDecimal("40").compareTo(first.personHours()));
        assertEquals(1, reports.search(null, team, null, DailyReportStatus.DRAFT, WorkShift.NIGHT, null, null, PageRequest.of(0, 10)).content().size());
        assertEquals(draft, reports.search(reports.findById(draft).code().toLowerCase(), null, null, null, null, null, null,
                PageRequest.of(0, 10)).content().getFirst().id());

        TeamPerformanceResponse performance = progress.byTeam(ep, today.minusDays(1), today).stream()
                .filter(row -> row.teamId().equals(team)).findFirst().orElseThrow();
        assertEquals("SETTING_OUT", performance.activityCode());
        assertEquals(0, new BigDecimal("3").compareTo(performance.quantity()));
        assertEquals(2, performance.days());
        assertEquals(0, new BigDecimal("1.5").compareTo(performance.perDay()));
        assertEquals(0, new BigDecimal("80").compareTo(performance.personHours()), "Two days of five people at eight hours");
        assertTrue(progress.byTeam(ep, today.plusDays(1), null).isEmpty());
    }

    // ------------------------------------------------------------------------------------------------

    // ------------------------------------------------------------------------------------------------
    // El avance puesto a mano, sin parte
    // ------------------------------------------------------------------------------------------------

    /**
     * Lo que ya estaba hecho en una linea se pone a mano de una vez: rellena solo lo que falta (lo de un parte, aunque
     * sea un borrador, no se toca), cuenta al momento, no es de ningun equipo, y pedirlo dos veces no hace nada.
     */
    @Test
    void markingAnActivityByHandFillsOnlyWhatIsMissingAndCountsAtOnce() {
        long ep = randomId();
        long track = randomId();
        long other = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> poles = profilesWithFoundation(track, ep, 4);
        profilesWithFoundation(other, ep, 2);
        UUID sent = reports.create(new DailyReportRequest(LocalDate.now().minusDays(1), WorkShift.DAY, team, ep, null, null)).id();
        add(sent, "SETTING_OUT", poles.get(0));
        reports.submit(sent);
        UUID draft = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        add(draft, "SETTING_OUT", poles.get(1));

        MarkingStatusResponse before = markings.status(ep, List.of(track));
        assertEquals("4 1 1 0 2", figures(before, "SETTING_OUT"), "total, done, draft, by hand, missing");
        assertEquals(List.of(track), before.tracksWithoutWireRuns());
        assertEquals("6 1 1 0 4", figures(markings.status(ep, null), "SETTING_OUT"), "Without tracks, the whole package");
        assertTrue(before.activities().stream().noneMatch(activity -> activity.code().equals("PORTAL")), "Nothing to do of it");

        actAsSupervisor();
        MarkingResultResponse result;
        try {
            result = markings.mark(marking(ep, List.of(track), "SETTING_OUT", " foundation_concrete ").notes("Hecho antes de la aplicacion").build());
        } finally {
            SecurityContextHolder.clearContext();
        }
        assertEquals(List.of("SETTING_OUT 2 1 1", "FOUNDATION_CONCRETE 4 0 0"), lines(result), "changed, already done, in a draft");
        assertEquals("4 3 1 2 0", figures(markings.status(ep, List.of(track)), "SETTING_OUT"));
        assertEquals("6 3 1 2 2", figures(markings.status(ep, List.of()), "SETTING_OUT"), "The other track is as it was");

        // Cuenta en el panel, en la via y en su tira y su mapa; la celda dice que es de una marca y no de un parte.
        assertEquals(0, new BigDecimal("3").compareTo(activity(progress.summary(ep), "SETTING_OUT").done()));
        TrackProgressResponse.Cell byHand = cell(track, poles.get(2), "SETTING_OUT");
        assertEquals(TrackProgressResponse.CellState.DONE, byHand.state());
        assertEquals(result.markingId(), byHand.markingId());
        assertNull(byHand.reportId());
        assertNull(cell(track, poles.get(0), "SETTING_OUT").markingId(), "That one is of its report");
        assertEquals(TrackProgressResponse.CellState.DRAFT, cell(track, poles.get(1), "SETTING_OUT").state());
        assertEquals(TrackMapLayout.State.IN_PROGRESS, progress.map(track).poles().get(2).parts().get(WorkStage.FOUNDATION).state());
        // Y no en el rendimiento: no lo hizo ningun equipo de estos.
        assertEquals(List.of("SETTING_OUT"), progress.byTeam(ep, null, null).stream().map(TeamPerformanceResponse::activityCode).toList());

        MarkingResultResponse again = markings.mark(marking(ep, List.of(track), "SETTING_OUT", "FOUNDATION_CONCRETE").build());
        assertNull(again.markingId(), "There was nothing left to mark");
        assertEquals(List.of("SETTING_OUT 0 3 1", "FOUNDATION_CONCRETE 0 4 0"), lines(again));

        List<MarkingResponse> list = markings.findAll(ep, PageRequest.of(0, 10)).content();
        assertEquals(1, list.size(), "And it left no empty marking");
        MarkingResponse marked = list.getFirst();
        assertEquals(List.of(track), marked.trackIds());
        assertEquals(List.of("SETTING_OUT", "FOUNDATION_CONCRETE"), marked.activities().stream().map(MarkingResponse.Activity::code).toList());
        assertEquals(6, marked.elements());
        assertEquals(6, marked.remainingElements());
        assertEquals("Hecho antes de la aplicacion", marked.notes());
        assertEquals("produccion.responsable", marked.markedBy());

        // Un parte no lo vuelve a registrar, y se dice por que.
        ProgressRuleException refused = assertThrows(ProgressRuleException.class, () -> add(draft, "SETTING_OUT", poles.get(2)));
        assertTrue(refused.getMessage().contains("by hand"), refused.getMessage());

        // Deshacer quita sus lineas y deja la marca, con quien la deshizo.
        MarkingResponse undone = markings.undo(marked.id());
        assertEquals(0, undone.remainingElements());
        assertEquals(6, undone.elements());
        assertNotNull(undone.undoneAt());
        assertEquals("4 1 1 0 2", figures(markings.status(ep, List.of(track)), "SETTING_OUT"), "What is in the reports is still there");
        assertThrows(ProgressRuleException.class, () -> markings.undo(marked.id()), "Only once");
        assertThrows(NotFoundException.class, () -> markings.undo(UUID.randomUUID()));
        assertEquals(1, add(draft, "SETTING_OUT", poles.get(2)).size(), "Free again");
    }

    /** Uno a uno: un poste vale para sus mensulas y su seccionador, y lo suelto se marca y se desmarca suelto. */
    @Test
    void aSingleElementIsMarkedAndClearedAndAPoleStandsForWhatHangsFromIt() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        long first = randomId();
        long second = randomId();
        long[] arms = {randomId(), randomId(), randomId()};
        long switchId = randomId();
        handle(CONFIGURATION, profile(first, "P-1", track, ep, "50", 1, Map.of("cantilevers", List.of(Map.of("id", arms[0]), Map.of("id", arms[1])))), null);
        handle(CONFIGURATION, profile(second, "P-2", track, ep, "100", 2, Map.of("cantilevers", List.of(Map.of("id", arms[2])))), null);
        Map<String, Object> disconnector = new HashMap<>();
        disconnector.put("id", switchId);
        disconnector.put("name", "S-1");
        disconnector.put("profile", Map.of("id", first, "profileId", "P-1", "kp", new BigDecimal("50"), "trackId", track));
        handle(CONFIGURATION, event("disconnector", switchId, "updated", disconnector), null);
        UUID pole = element(WorkElementType.PROFILE, first).getId();
        UUID otherPole = element(WorkElementType.PROFILE, second).getId();
        UUID arm = element(WorkElementType.CANTILEVER, arms[0]).getId();
        UUID otherArm = element(WorkElementType.CANTILEVER, arms[2]).getId();
        String equipment = activities.findAll().stream().filter(activity -> activity.scope() == WorkScope.DISCONNECTOR)
                .map(ActivityResponse::code).findFirst().orElseThrow();

        // El poste: su izado, el montaje de sus dos mensulas y su seccionador. Del otro poste, nada.
        MarkingResultResponse result = markings.mark(marking(ep, List.of(track), "POLE_ERECTION", "CANTILEVER_ASSEMBLY", equipment)
                .elements(pole).build());
        assertEquals(Map.of("POLE_ERECTION", "1", "CANTILEVER_ASSEMBLY", "2", equipment, "1"), result.lines().stream()
                .collect(Collectors.toMap(MarkingResultResponse.Line::activityCode, line -> line.changed().toPlainString())));
        assertEquals(TrackProgressResponse.CellState.PENDING, cell(track, otherPole, "POLE_ERECTION").state());

        // Una mensula suelta, con una sola actividad; y donde no aplica no marca nada.
        assertEquals(List.of("CANTILEVER_ADJUSTMENT 1 0 0"), lines(markings.mark(marking(ep, List.of(track), "CANTILEVER_ADJUSTMENT").elements(otherArm).build())));
        assertNull(markings.mark(marking(ep, List.of(track), "FOUNDATION_CONCRETE").elements(pole).build()).markingId(), "It has no foundation");

        // Se desmarca suelta: solo esa actividad de esa mensula, y la marca dice cuanto le queda.
        assertEquals(List.of("CANTILEVER_ASSEMBLY 1 0 0"), lines(markings.clear(marking(ep, List.of(track), "CANTILEVER_ASSEMBLY").elements(arm).build())));
        assertEquals(TrackProgressResponse.CellState.PENDING, cell(track, arm, "CANTILEVER_ASSEMBLY").state());
        assertEquals("3 1 0 1 2", figures(markings.status(ep, List.of(track)), "CANTILEVER_ASSEMBLY"));
        MarkingResponse marked = markings.findAll(ep, PageRequest.of(0, 10)).content().stream()
                .filter(candidate -> candidate.id().equals(result.markingId())).findFirst().orElseThrow();
        assertEquals(4, marked.elements());
        assertEquals(3, marked.remainingElements());

        // Lo de un parte no se desmarca: se cambia en su parte.
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        add(report, "POLE_ERECTION", otherPole);
        reports.submit(report);
        assertEquals(List.of("POLE_ERECTION 0 1 0"), lines(markings.clear(marking(ep, List.of(track), "POLE_ERECTION").elements(otherPole).build())));
        assertEquals(TrackProgressResponse.CellState.DONE, cell(track, otherPole, "POLE_ERECTION").state());

        // Con algo elegido, cada actividad dice sobre que: ninguna marca la via entera por descuido.
        assertThrows(ValidationException.class, () -> markings.mark(marking(ep, List.of(track), "POLE_ERECTION", "MESSENGER_STRINGING").elements(pole).build()));
        assertThrows(ValidationException.class, () -> markings.mark(marking(ep, List.of(track), "POLE_ERECTION").stretch("0", "100").build()));
        assertThrows(ValidationException.class, () -> markings.clear(marking(ep, List.of(track), "POLE_ERECTION").build()), "Clearing says what");
        assertThrows(ValidationException.class, () -> markings.mark(marking(randomId(), List.of(), "POLE_ERECTION").elements(pole).build()), "Of another package");
        assertThrows(NotFoundException.class, () -> markings.mark(marking(ep, List.of(), "POLE_ERECTION").elements(UUID.randomUUID()).build()));
        assertThrows(NotFoundException.class, () -> markings.mark(marking(ep, List.of(), "NOPE").build()));
    }

    /** El tendido: un canton entero o entre dos KP, sin pasar nunca de su longitud y respetando lo de un borrador. */
    @Test
    void aWireRunIsMarkedWholeOrBetweenTwoKpWithoutPassingItsLength() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        profilesWithFoundation(track, ep, 4);
        // Mide 180 m de hilo entre dos KP que distan 150.
        WireRunResponse run = wireRuns.create(new WireRunRequest("C-01", track, new BigDecimal("50"), new BigDecimal("200"), new BigDecimal("180"), null));
        WireRunResponse feeder = wireRuns.create(new WireRunRequest("F-01", track, new BigDecimal("50"), new BigDecimal("200"), null, null, WireSystem.FEEDER));
        UUID draft = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        reports.addEntries(draft, new ProgressEntriesRequest("DROPPERS", null, run.id(), new BigDecimal("60"), null, new BigDecimal("50"), new BigDecimal("100")));
        assertTrue(markings.status(ep, List.of(track)).tracksWithoutWireRuns().isEmpty());

        // Por mitades llega justo a su longitud, y con su sitio: el mapa pinta el vano que toca.
        MarkingResultResponse half = markings.mark(marking(ep, List.of(track), "MESSENGER_STRINGING").runs(run.id()).stretch("125", "0").build());
        assertEquals(List.of("MESSENGER_STRINGING 90 0 0"), lines(half));
        assertEquals("180 90 0 90 90", figures(markings.status(ep, List.of(track)), "MESSENGER_STRINGING"));
        assertEquals(List.of("MESSENGER_STRINGING 90 90 0"), lines(markings.mark(marking(ep, List.of(track), "MESSENGER_STRINGING").stretch("100", "900").build())),
                "Without saying which wire runs, all of the track's between those kp; what was done is not done twice");
        assertEquals(0, BigDecimal.ONE.compareTo(progress.map(track).wireRuns().stream().filter(wire -> wire.id().equals(run.id())).findFirst()
                .orElseThrow().activities().stream().filter(wire -> wire.code().equals("MESSENGER_STRINGING")).findFirst().orElseThrow().ratio()));

        // Todo el tendido de la via: cada tramo, con las actividades de su sistema; de las pendolas, lo que deja el borrador.
        List<String> wiring = activities.findAll().stream().filter(activity -> activity.scope() == WorkScope.WIRE_RUN).map(ActivityResponse::code).toList();
        MarkingResultResponse all = markings.mark(marking(ep, List.of(track), wiring.toArray(String[]::new)).build());
        Map<String, String> changed = all.lines().stream().collect(Collectors.toMap(MarkingResultResponse.Line::activityCode,
                line -> line.changed().stripTrailingZeros().toPlainString()));
        assertEquals("0", changed.get("MESSENGER_STRINGING"));
        assertEquals("120", changed.get("DROPPERS"));
        assertEquals("180", changed.get("CONTACT_WIRE_STRINGING"));
        assertEquals("150", changed.get("FEEDER_CABLE"), "Only on the feeder");
        assertEquals("0", changed.get("RETURN_CABLE"), "There is none on this track");
        assertEquals("180 120 60 120 0", figures(markings.status(ep, List.of(track)), "DROPPERS"));
        TrackProgressResponse.Metres droppers = progress.track(track).wireRuns().stream().filter(wire -> wire.id().equals(run.id())).findFirst()
                .orElseThrow().metres().get("DROPPERS");
        assertEquals("120 60 120", droppers.done().stripTrailingZeros().toPlainString() + " " + droppers.draft().stripTrailingZeros().toPlainString()
                + " " + droppers.manual().stripTrailingZeros().toPlainString());
        reports.submit(draft);
        assertEquals("180 180 0 120 0", figures(markings.status(ep, List.of(track)), "DROPPERS"), "The report completes it");
        assertThrows(ProgressRuleException.class, () -> wireRuns.delete(run.id()), "It has progress on it");

        // Desmarcar un canton quita lo puesto a mano, entero, y deja lo del parte.
        assertEquals(List.of("DROPPERS 120 60 0"), lines(markings.clear(marking(ep, List.of(track), "DROPPERS").runs(run.id()).build())));
        assertThrows(ValidationException.class, () -> markings.clear(marking(ep, List.of(track), "DROPPERS").runs(run.id()).stretch("50", "100").build()));
        assertThrows(ValidationException.class, () -> markings.mark(marking(ep, List.of(), "MESSENGER_STRINGING").runs(wireRuns.create(
                new WireRunRequest("C-01", randomId(), BigDecimal.ZERO, BigDecimal.TEN, null, null)).id()).build()), "Of another package");
        assertThrows(ValidationException.class, () -> markings.mark(new MarkingRequest(ep, List.of(track), List.of("DROPPERS"), null, List.of(feeder.id()),
                BigDecimal.TEN, null, null)), "One kp alone");
    }

    /** Marcar obra antigua no es un hito: no se publica, y el parte que despues toque esa actividad tampoco lo cuenta como nuevo. */
    @Test
    void whatIsMarkedByHandIsNeverAMilestoneUnlessAReportCompletesItAfterItIsUndone() {
        long ep = randomId();
        long track = randomId();
        long other = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> poles = profilesWithFoundation(track, ep, 2);
        List<UUID> others = profilesWithFoundation(other, ep, 1);

        UUID byHand = markings.mark(marking(ep, List.of(), "SETTING_OUT").build()).markingId();
        assertTrue(milestonesOf(ep).isEmpty(), "It was already done before");
        // Una mitad a mano y la otra en un parte: la completa el parte, y eso si es noticia.
        markings.mark(marking(ep, List.of(track), "POLE_ERECTION").elements(poles.get(0)).build());
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        add(report, "POLE_ERECTION", poles.get(1));
        reports.submit(report);
        assertEquals(List.of("track-" + track + "-POLE_ERECTION"), milestonesOf(ep).stream().map(DomainEvent::entityId).toList());

        // Deshecha la marca, se olvida: el parte que lo complete lo dice.
        markings.undo(byHand);
        UUID night = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, null, null)).id();
        reports.addEntries(night, new ProgressEntriesRequest("SETTING_OUT", List.of(poles.get(0), poles.get(1), others.getFirst()), null, null, null));
        reports.submit(night);
        assertEquals(List.of("TRACK", "TRACK", "PACKAGE"), milestonesOf(ep).stream().skip(1).map(event -> event.values().get("scope").toString()).toList());
    }

    /** Marcar una via al 100 % mientras un parte registra lo mismo: ni falla ninguno por un interbloqueo ni se cuenta dos veces. */
    @Test
    void aReportAndAMarkingOfTheSameAtOnceNeverCountItTwice() throws Exception {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        List<UUID> poles = profilesWithFoundation(track, ep, 40);
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();

        List<Throwable> failures = runAtOnce(
                () -> reports.addEntries(report, new ProgressEntriesRequest("SETTING_OUT", poles, null, null, null)),
                () -> markings.mark(marking(ep, List.of(track), "SETTING_OUT").build()));

        // Si la marca llego antes, el parte recibe su 409 (por la regla o por el indice unico); nunca otra cosa.
        assertTrue(failures.stream().allMatch(failure -> failure instanceof ProgressRuleException
                || failure instanceof org.springframework.dao.DataIntegrityViolationException), failures.toString());
        MarkingStatusResponse.Activity after = markings.status(ep, List.of(track)).activities().stream()
                .filter(activity -> activity.code().equals("SETTING_OUT")).findFirst().orElseThrow();
        assertEquals(0, new BigDecimal("40").compareTo(after.done().add(after.draft())), "All of them, once each");
        assertEquals(0, BigDecimal.ZERO.compareTo(after.pending()));
    }

    /** Los cantones de unas vias que no tienen ninguno, de una vez; el que trae un aviso vuelve para revisarlo. */
    @Test
    void theProposedWireRunsOfTracksWithoutAnyAreCreatedAtOnce() {
        long track = randomId();
        long tooLong = randomId();
        long bare = randomId();
        Map<String, Object> anchored = Map.of("anchorages", List.of(Map.of("id", 1, "code", "CP+AnMC")));
        for (long each : new long[]{track, tooLong}) {
            handle(CONFIGURATION, profile(randomId(), "A-1", each, 9L, "1000", 1, anchored), null);
            handle(CONFIGURATION, profile(randomId(), "A-2", each, 9L, each == track ? "2200" : "3200", 2, anchored), null);
        }
        handle(CONFIGURATION, profile(randomId(), "P-1", bare, 9L, "1000", 1, Map.of()), null);

        WireRunsFromProposalsResponse result = wireRuns.createFromProposals(new WireRunsFromProposalsRequest(List.of(track, tooLong, bare, track), null));

        assertEquals(List.of(track + " C-01 FLEXIBLE"), result.created().stream().map(run -> run.trackId() + " " + run.code() + " " + run.system()).toList());
        assertEquals(List.of(tooLong), result.toReview().stream().map(WireRunProposal::trackId).toList());
        assertNotNull(result.toReview().getFirst().warning());
        assertEquals(List.of(bare), result.skipped(), "Nothing comes out of it");
        assertEquals(List.of(track), wireRuns.createFromProposals(new WireRunsFromProposalsRequest(List.of(track), null)).skipped(), "It already has its own");
        assertEquals(1, wireRuns.search(null, track, null, PageRequest.of(0, 10)).content().size());
    }

    private static MarkingBuilder marking(long executionPackageId, List<Long> trackIds, String... activityCodes) {
        return new MarkingBuilder(executionPackageId, trackIds, List.of(activityCodes));
    }

    /** Una marca, dicha por partes: tiene ocho campos y cada caso usa dos o tres. */
    private static final class MarkingBuilder {
        private final long executionPackageId;
        private final List<Long> trackIds;
        private final List<String> activityCodes;
        private List<UUID> elementIds;
        private List<UUID> wireRunIds;
        private BigDecimal fromKp;
        private BigDecimal toKp;
        private String notes;

        private MarkingBuilder(long executionPackageId, List<Long> trackIds, List<String> activityCodes) {
            this.executionPackageId = executionPackageId;
            this.trackIds = trackIds;
            this.activityCodes = activityCodes;
        }

        MarkingBuilder elements(UUID... ids) {
            elementIds = List.of(ids);
            return this;
        }

        MarkingBuilder runs(UUID... ids) {
            wireRunIds = List.of(ids);
            return this;
        }

        MarkingBuilder stretch(String from, String to) {
            fromKp = new BigDecimal(from);
            toKp = new BigDecimal(to);
            return this;
        }

        MarkingBuilder notes(String text) {
            notes = text;
            return this;
        }

        MarkingRequest build() {
            return new MarkingRequest(executionPackageId, trackIds, activityCodes, elementIds, wireRunIds, fromKp, toKp, notes);
        }
    }

    /** {@code total done draft manual pending} de una actividad. */
    private static String figures(MarkingStatusResponse status, String code) {
        MarkingStatusResponse.Activity activity = status.activities().stream().filter(candidate -> candidate.code().equals(code)).findFirst().orElseThrow();
        return java.util.stream.Stream.of(activity.total(), activity.done(), activity.draft(), activity.manual(), activity.pending())
                .map(value -> value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString()).collect(Collectors.joining(" "));
    }

    /** {@code CODIGO marcado hecho borrador} de cada actividad. */
    private static List<String> lines(MarkingResultResponse result) {
        return result.lines().stream().map(line -> line.activityCode() + " " + java.util.stream.Stream.of(line.changed(), line.alreadyDone(), line.draft())
                .map(value -> value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString()).collect(Collectors.joining(" "))).toList();
    }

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

    private IncomingEvent vehicleExample(String event) throws IOException {
        try (InputStream body = BusinessLayerTest.class.getResourceAsStream("/contracts/mto-resources/vehicle-" + event + ".json")) {
            return json.readValue(Objects.requireNonNull(body), IncomingEventMessage.class).data();
        }
    }

    private FleetVehicleResponse fleetVehicle(UUID id) {
        return teams.findVehicles(null).stream().filter(vehicle -> vehicle.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("Vehicle " + id + " is not kept"));
    }

    /** Un vehiculo de la flota con los datos del ejemplo de mto-resources y su propio id y codigo; devuelve su id. */
    private UUID fleetVehicle(String codePrefix, boolean active) {
        UUID id = UUID.randomUUID();
        Map<String, Object> values;
        try {
            values = new HashMap<>(vehicleExample("created").values());
        } catch (IOException unreadable) {
            throw new IllegalStateException(unreadable);
        }
        values.put("code", codePrefix + "-" + id.toString().substring(0, 8));
        values.put("active", active);
        handle(RESOURCES, new IncomingEvent("vehicle", id.toString(), active ? "created" : "deactivated", values), null);
        return id;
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

    /** Un equipo de construccion con el jefe y los cuatro linemen del ejemplo de mto-resources, en ese paquete. */
    // ------------------------------------------------------------------------------------------------
    // El material de un parte y su salida de mto-stock
    // ------------------------------------------------------------------------------------------------

    /**
     * El material se apunta en el borrador con la copia de como lo tiene el almacen, y no sale de el hasta que
     * el parte se envia: entonces cada linea es una salida contra el proyecto del paquete (EP-id), con el
     * codigo del parte como referencia y la propia linea como clave de idempotencia. Lo que ya salio no vuelve a
     * pedirse.
     */
    @Test
    void theMaterialOfAReportLeavesTheWarehouseOnceWhenItIsSubmitted() {
        stock.reset(true);
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            List<UUID> profiles = profilesWithFoundation(randomId(), ep, 1);
            UUID project = UUID.randomUUID();
            stock.projects.put("EP-" + ep, project);
            UUID material = UUID.randomUUID();
            UUID warehouse = UUID.randomUUID();
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null));
            add(report.id(), "SETTING_OUT", profiles.getFirst());

            MaterialUsageResponse line = materials.add(report.id(), new MaterialUsageRequest(material, warehouse, new BigDecimal("12.500000"), " Macizo 1 "));

            assertEquals(MaterialSyncStatus.PENDING, line.stockStatus());
            assertEquals(List.of("HA-25", "Hormigon HA-25", "m3", "Macizo 1"),
                    List.of(line.materialCode(), line.materialName(), line.unitOfMeasure(), line.notes()));
            assertTrue(stock.outputs.isEmpty(), "Nothing leaves the warehouse while the report is a draft");
            assertThrows(ReportRuleException.class, () -> materials.sync(report.id(), line.id()), "A draft does not sync");
            assertEquals(1, reports.findById(report.id()).materials().size());
            assertTrue(reports.findById(report.id()).version() > report.version(), "Touching its materials touches the report");

            reports.submit(report.id());
            materials.syncReport(report.id());

            MaterialUsageResponse synced = reports.findById(report.id()).materials().getFirst();
            assertEquals(MaterialSyncStatus.SYNCED, synced.stockStatus());
            assertNotNull(synced.syncedAt());
            assertEquals(List.of(new FakeStockClient.Output(material, warehouse, project, new BigDecimal("12.500000"), report.code(), "Macizo 1",
                    new StockClient.StockOrigin(report.id(), report.code()), "mto-production:material-usage:" + line.id())), stock.outputs,
                    "The output says the report it comes from, its id and its code, and its reference and notes as before");

            materials.syncReport(report.id());
            assertEquals(MaterialSyncStatus.SYNCED, materials.sync(report.id(), line.id()).stockStatus());
            assertEquals(1, stock.outputs.size(), "What already left is not asked for again");
        } finally {
            stock.reset(false);
        }
    }

    /**
     * Un almacen que no contesta deja la linea FAILED, y uno que dice que no, REJECTED con su codigo y su
     * motivo; ninguno de los dos deshace el envio del parte, y la linea se reintenta con la misma clave. Un
     * parte devuelto a borrador conserva lo que ya salio: esa linea no se quita.
     */
    @Test
    void aWarehouseThatDoesNotAnswerOrSaysNoLeavesTheLineToRetryAndNeverUndoesTheReport() {
        stock.reset(true);
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            List<UUID> profiles = profilesWithFoundation(randomId(), ep, 1);
            UUID project = UUID.randomUUID();
            stock.projects.put("EP-" + ep, project);
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, null, null));
            add(report.id(), "SETTING_OUT", profiles.getFirst());
            MaterialUsageResponse line = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, null));
            MaterialUsageResponse spare = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));
            materials.delete(report.id(), spare.id());

            stock.next = new StockUnavailableException("mto-stock is unavailable");
            reports.submit(report.id());
            materials.syncReport(report.id());

            DailyReportResponse submitted = reports.findById(report.id());
            assertEquals(DailyReportStatus.SUBMITTED, submitted.status(), "The report is submitted all the same");
            assertEquals(1, submitted.materials().size());
            assertEquals(MaterialSyncStatus.FAILED, submitted.materials().getFirst().stockStatus());
            assertTrue(submitted.materials().getFirst().stockError().contains("unavailable"));

            stock.next = new StockRejectedException("Not enough stock: available 2, requested 10", 409, "STK-001", null);
            MaterialUsageResponse rejected = materials.sync(report.id(), line.id());
            assertEquals(MaterialSyncStatus.REJECTED, rejected.stockStatus());
            assertEquals("STK-001", rejected.stockErrorCode());
            assertEquals("Not enough stock: available 2, requested 10", rejected.stockError());
            assertTrue(stock.outputs.isEmpty());

            actAs("otro.jefe", SecurityRoles.PRODUCTION_WRITE);
            constructionTeam(randomId(), "otro.jefe");
            assertThrows(ScopeDeniedException.class, () -> materials.sync(report.id(), line.id()), "Only within the scope of whoever writes");

            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE);
            MaterialUsageResponse synced = materials.sync(report.id(), line.id());
            assertEquals(MaterialSyncStatus.SYNCED, synced.stockStatus());
            assertNull(synced.stockError());
            assertNull(synced.stockErrorCode());
            assertEquals("mto-production:material-usage:" + line.id(), stock.outputs.getFirst().idempotencyKey());
            assertEquals(project, stock.outputs.getFirst().projectId());
            assertEquals(new StockClient.StockOrigin(report.id(), report.code()), stock.outputs.getFirst().origin(),
                    "An output asked for afterwards carries the origin of its report too");
            assertEquals(report.code(), stock.outputs.getFirst().externalReference());

            actAsSupervisor();
            reports.reject(report.id(), "Faltan los macizos");
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE);
            assertThrows(ReportRuleException.class, () -> materials.delete(report.id(), line.id()), "Its material already left the warehouse");
            assertThrows(NotFoundException.class, () -> materials.delete(report.id(), spare.id()));
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            assertThrows(ReportRuleException.class, () -> reports.delete(report.id()), "Nor the report that carries it");
            assertEquals(1, reports.findById(report.id()).materials().size());
        } finally {
            stock.reset(false);
        }
    }

    /**
     * Toda salida de una linea lleva el mismo cuerpo: sin el proyecto del paquete en el almacen no se pide (una
     * salida sin proyecto repetida despues con el seria otra peticion con la misma clave), y la linea espera
     * PENDING, porque seguro que no salio; el proyecto se busca una vez por pasada, no una por linea. Un
     * almacen que no contesta para la pasada en la primera linea, y una linea sin respuesta no se quita ni deja
     * borrar su parte: su salida pudo llegar. La rechazada si se quita.
     */
    @Test
    void aLineWaitsForItsProjectAndOneWithoutAnAnswerIsNotRemoved() {
        stock.reset(true);
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Solo acopio"));
            MaterialUsageResponse first = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));
            MaterialUsageResponse second = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, null));
            MaterialUsageResponse third = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, null));
            reports.submit(report.id());

            materials.syncReport(report.id());
            assertEquals(0, stock.attempts.get(), "Without its project nothing is asked");
            assertEquals(1, stock.projectLookups.get("EP-" + ep), "One lookup of the project for the three lines of the pass");
            MaterialUsageResponse waiting = materials.sync(report.id(), first.id());
            assertEquals(MaterialSyncStatus.PENDING, waiting.stockStatus(), "It was never asked for: it did not leave");
            assertTrue(waiting.stockError().contains("EP-" + ep), waiting.stockError());
            stockRetry.retryLinesUnchangedSince(Instant.now().plusSeconds(60));
            assertEquals(3, stock.projectLookups.get("EP-" + ep), "And one for the whole scheduled pass");

            UUID project = UUID.randomUUID();
            stock.projects.put("EP-" + ep, project);
            stock.down = true;
            materials.syncReport(report.id());
            assertEquals(1, attemptsOf(List.of(first, second, third)), "The pass stops at the first line the warehouse does not answer");

            stock.down = false;
            assertEquals(MaterialSyncStatus.SYNCED, materials.sync(report.id(), first.id()).stockStatus());
            assertEquals(project, stock.outputs.getFirst().projectId());
            stock.next = new StockRejectedException("Material retired", 422, "MAT-001", null);
            assertEquals(MaterialSyncStatus.REJECTED, materials.sync(report.id(), second.id()).stockStatus());
            stock.next = new StockUnavailableException("mto-stock is unavailable");
            assertEquals(MaterialSyncStatus.FAILED, materials.sync(report.id(), third.id()).stockStatus());

            actAsSupervisor();
            reports.reject(report.id(), "Falta el avance");
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            materials.delete(report.id(), second.id());
            ReportRuleException inDoubt = assertThrows(ReportRuleException.class, () -> materials.delete(report.id(), third.id()),
                    "It may have left: only its key says");
            assertTrue(inDoubt.getMessage().contains("asked again automatically"), inDoubt.getMessage());
            assertThrows(ReportRuleException.class, () -> reports.delete(report.id()));
            assertEquals(2, reports.findById(report.id()).materials().size());
        } finally {
            stock.reset(false);
        }
    }

    /**
     * Enviar un parte no espera al almacen mas que {@code app.stock.sync.deadline}, tenga las lineas que tenga:
     * cumplido, la linea que estaba en el aire queda FAILED (sin respuesta: su salida pudo llegar), las que no se
     * llegaron a pedir siguen PENDING y la peticion responde. La vuelta programada las saca despues, con la misma
     * clave y el mismo cuerpo: lo que el almacen ya hubiera hecho no se hace dos veces.
     */
    @Test
    void aSlowWarehouseDoesNotHoldTheSubmissionBeyondItsDeadlineAndTheRetrySettlesWhatWasLeft() throws Exception {
        stock.reset(true);
        Duration usual = materialsImpl.getDeadline();
        materialsImpl.setDeadline(Duration.ofMillis(400));
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            stock.projects.put("EP-" + ep, UUID.randomUUID());
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Solo acopio"));
            UUID slowMaterial = UUID.randomUUID();
            MaterialUsageResponse first = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));
            MaterialUsageResponse slow = materials.add(report.id(), new MaterialUsageRequest(slowMaterial, UUID.randomUUID(), BigDecimal.TEN, null));
            MaterialUsageResponse never = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, null));
            reports.submit(report.id());
            stock.hangOn = slowMaterial;

            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> materials.syncReport(report.id()),
                    "The submission waits for the warehouse without a deadline");

            Map<UUID, MaterialUsageResponse> lines = linesOf(report.id());
            assertEquals(MaterialSyncStatus.SYNCED, lines.get(first.id()).stockStatus());
            assertEquals(MaterialSyncStatus.FAILED, lines.get(slow.id()).stockStatus(), "In the air at the deadline: it may have left");
            assertTrue(lines.get(slow.id()).stockError().contains("did not answer within 400 ms"), lines.get(slow.id()).stockError());
            assertEquals(MaterialSyncStatus.PENDING, lines.get(never.id()).stockStatus(), "Never asked for");
            assertEquals(0, stock.attemptsOf(never.materialId()));

            // El almacen termina la salida cuando ya nadie la espera: la linea sigue sin respuesta.
            stock.hang.countDown();
            awaitUntil(() -> stock.outputs.stream().anyMatch(output -> output.materialId().equals(slowMaterial)));
            assertEquals(MaterialSyncStatus.FAILED, linesOf(report.id()).get(slow.id()).stockStatus());
            assertEquals(0, stock.attemptsOf(never.materialId()), "After the deadline no other line is started");

            stockRetry.retryFailedLines();
            assertEquals(1, stock.attemptsOf(slowMaterial), "A report submitted a moment ago is left to its own pass");
            assertEquals(0, stock.attemptsOf(never.materialId()));

            assertTrue(stockRetry.retryLinesUnchangedSince(Instant.now().plusSeconds(60)) >= 2);

            lines = linesOf(report.id());
            assertEquals(MaterialSyncStatus.SYNCED, lines.get(slow.id()).stockStatus());
            assertNull(lines.get(slow.id()).stockError());
            assertEquals(MaterialSyncStatus.SYNCED, lines.get(never.id()).stockStatus());
            List<FakeStockClient.Output> slowOutputs = stock.outputs.stream().filter(output -> output.materialId().equals(slowMaterial)).toList();
            assertEquals(2, slowOutputs.size());
            assertEquals(slowOutputs.getFirst(), slowOutputs.getLast(), "The same key and the same body: mto-stock does it once");
            assertEquals("mto-production:material-usage:" + slow.id(), slowOutputs.getFirst().idempotencyKey());
        } finally {
            stock.hang.countDown();
            materialsImpl.setDeadline(usual);
            stock.reset(false);
        }
    }

    /**
     * Una linea queda en duda ANTES de que su salida viaje: mientras el almacen la tiene en el aire ya no se
     * puede quitar, ni borrar su parte, aunque el parte vuelva a borrador entre medias. Sin esa marca, el material
     * saldria y no quedaria linea. Lo que seguro no viajo (el circuito abierto no llamo) vuelve a PENDING y si se
     * quita. Y la linea en duda de un parte devuelto a borrador la liquida la vuelta programada, con la misma
     * clave; la que solo estaba pendiente en ese borrador no se pide.
     */
    @Test
    void aLineIsInDoubtBeforeItsOutputTravelsAndWhatNeverTravelledIsNot() throws Exception {
        stock.reset(true);
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            UUID project = UUID.randomUUID();
            stock.projects.put("EP-" + ep, project);
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Solo acopio"));
            UUID flying = UUID.randomUUID();
            MaterialUsageResponse line = materials.add(report.id(), new MaterialUsageRequest(flying, UUID.randomUUID(), BigDecimal.TEN, null));
            MaterialUsageResponse notCalled = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));
            reports.submit(report.id());
            stock.hangOn = flying;
            stock.notCalled.add(notCalled.materialId());

            java.util.concurrent.CompletableFuture<Void> pass = java.util.concurrent.CompletableFuture.runAsync(() -> materials.syncReport(report.id()));
            awaitUntil(() -> stock.attemptsOf(flying) == 1);
            assertEquals(MaterialSyncStatus.FAILED, linesOf(report.id()).get(line.id()).stockStatus(), "In doubt while its output is in the air");
            actAsSupervisor();
            reports.reject(report.id(), "Falta el avance");
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            assertThrows(ReportRuleException.class, () -> materials.delete(report.id(), line.id()), "Its output is travelling");
            assertThrows(ReportRuleException.class, () -> reports.delete(report.id()));

            stock.hang.countDown();
            pass.get(5, java.util.concurrent.TimeUnit.SECONDS);
            Map<UUID, MaterialUsageResponse> lines = linesOf(report.id());
            assertEquals(MaterialSyncStatus.SYNCED, lines.get(line.id()).stockStatus(), "The answer replaces the mark");
            assertEquals(MaterialSyncStatus.PENDING, lines.get(notCalled.id()).stockStatus(), "The open circuit never called: it did not leave");
            assertEquals(0, stock.outputs.stream().filter(output -> output.materialId().equals(notCalled.materialId())).count());
            materials.delete(report.id(), notCalled.id());

            // Otro parte: una linea sin respuesta y otra sin pedir, y el parte vuelve a borrador.
            DailyReportResponse returned = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, null, "Solo acopio"));
            MaterialUsageResponse doubtful = materials.add(returned.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, null));
            MaterialUsageResponse untouched = materials.add(returned.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));
            reports.submit(returned.id());
            stock.unanswered.add(doubtful.materialId());
            materials.syncReport(returned.id());
            actAsSupervisor();
            reports.reject(returned.id(), "Falta el avance");
            stock.unanswered.clear();

            stockRetry.retryLinesUnchangedSince(Instant.now().plusSeconds(60));

            lines = linesOf(returned.id());
            assertEquals(MaterialSyncStatus.SYNCED, lines.get(doubtful.id()).stockStatus(), "What may have left is confirmed, draft or not");
            List<FakeStockClient.Output> confirmed = stock.outputs.stream().filter(output -> output.materialId().equals(doubtful.materialId())).toList();
            assertEquals(1, confirmed.size());
            assertEquals("mto-production:material-usage:" + doubtful.id(), confirmed.getFirst().idempotencyKey());
            assertEquals(project, confirmed.getFirst().projectId());
            assertEquals(new StockClient.StockOrigin(returned.id(), returned.code()), confirmed.getFirst().origin(),
                    "The retry repeats the output with the origin of its report");
            assertEquals(MaterialSyncStatus.PENDING, lines.get(untouched.id()).stockStatus());
            assertEquals(0, stock.attemptsOf(untouched.materialId()), "Nothing new of a draft leaves the warehouse");
        } finally {
            stock.hang.countDown();
            stock.reset(false);
        }
    }

    /**
     * Se envia el parte con el almacen caido de forma que la salida seguro no salio de aqui (sin token, sin
     * conexion: {@code StockNotCalledException}), y el supervisor lo rechaza: la linea no queda en duda. Sigue
     * PENDING, la vuelta programada no saca el material de un borrador, y se puede quitar.
     */
    @Test
    void aLineWhoseOutputNeverLeftIsNotInDoubtAndIsRemovedAfterItsReportIsRejected() {
        stock.reset(true);
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            stock.projects.put("EP-" + ep, UUID.randomUUID());
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Solo acopio"));
            MaterialUsageResponse line = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, null));
            stock.notCalled.add(line.materialId());
            reports.submit(report.id());
            materials.syncReport(report.id());
            assertEquals(MaterialSyncStatus.PENDING, linesOf(report.id()).get(line.id()).stockStatus(), "It never left: not in doubt");

            actAsSupervisor();
            reports.reject(report.id(), "Falta el avance");
            stock.notCalled.clear();
            stockRetry.retryLinesUnchangedSince(Instant.now().plusSeconds(60));

            assertEquals(MaterialSyncStatus.PENDING, linesOf(report.id()).get(line.id()).stockStatus());
            assertEquals(0, stock.attemptsOf(line.materialId()), "The retry takes nothing out of the warehouse for a draft");
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            materials.delete(report.id(), line.id());
            assertTrue(linesOf(report.id()).isEmpty());
        } finally {
            stock.reset(false);
        }
    }

    /**
     * Dos conversaciones a la vez sobre la misma linea (el boton y la vuelta programada): la primera marca y
     * pide, la segunda vuelve a marcar y pide, y a la primera el almacen le dice que no mientras la salida de la
     * segunda sigue en el aire. Ese rechazo ya no se apunta: la linea sigue en duda (no se puede quitar) hasta que
     * conteste la salida que vuela. Sin comparar la version de su propia marca, quedaba REJECTED y quitable.
     */
    @Test
    void anOutcomeDoesNotTakeOutOfDoubtALineThatAnotherConversationAskedForAgain() throws Exception {
        stock.reset(true);
        CountDownLatch first = new CountDownLatch(1);
        CountDownLatch second = new CountDownLatch(1);
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            stock.projects.put("EP-" + ep, UUID.randomUUID());
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Solo acopio"));
            UUID material = UUID.randomUUID();
            MaterialUsageResponse line = materials.add(report.id(), new MaterialUsageRequest(material, UUID.randomUUID(), BigDecimal.TEN, null));
            reports.submit(report.id());
            stock.script.put(material, attempt -> {
                try {
                    (attempt == 1 ? first : second).await(10, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                if (attempt == 1) {
                    throw new StockRejectedException("Not enough stock", 409, "STK-001", null);
                }
            });

            java.util.concurrent.CompletableFuture<Void> one = java.util.concurrent.CompletableFuture.runAsync(() -> materials.syncReport(report.id()));
            awaitUntil(() -> stock.attemptsOf(material) == 1);
            java.util.concurrent.CompletableFuture<Void> two = java.util.concurrent.CompletableFuture.runAsync(() -> materials.syncReport(report.id()));
            awaitUntil(() -> stock.attemptsOf(material) == 2);

            first.countDown();
            one.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(MaterialSyncStatus.FAILED, linesOf(report.id()).get(line.id()).stockStatus(),
                    "The output of the second conversation is still in the air");
            assertThrows(ReportRuleException.class, () -> materials.delete(report.id(), line.id()));

            second.countDown();
            two.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(MaterialSyncStatus.SYNCED, linesOf(report.id()).get(line.id()).stockStatus());
        } finally {
            first.countDown();
            second.countDown();
            stock.reset(false);
        }
    }

    /**
     * La vuelta programada pide las salidas que esperan (sin respuesta o sin pedir) de partes enviados, y solo
     * esas: ni la rechazada, ni la de un borrador. Para en la primera linea que el almacen no contesta, y la
     * vuelta siguiente empieza por la de despues. Una sola a la vez: con el cerrojo de sesion cogido (otra
     * replica), no hace nada.
     */
    @Test
    void theScheduledRetryAsksForWhatWaitsStopsAtTheFirstUnansweredLineAndRunsOnceAtATime() {
        stock.reset(true);
        try {
            long ep = randomId();
            UUID team = constructionTeam(ep);
            stock.projects.put("EP-" + ep, UUID.randomUUID());
            actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE);
            DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Solo acopio"));
            List<MaterialUsageResponse> waiting = new ArrayList<>();
            for (int index = 0; index < 3; index++) {
                waiting.add(materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null)));
            }
            MaterialUsageResponse refused = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.TEN, null));
            DailyReportResponse draft = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, null, "Solo acopio"));
            MaterialUsageResponse drafted = materials.add(draft.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));
            reports.submit(report.id());
            // La pasada del envio para en la primera: una sin respuesta y dos sin pedir. La cuarta se rechaza a mano.
            waiting.forEach(line -> stock.unanswered.add(line.materialId()));
            materials.syncReport(report.id());
            stock.next = new StockRejectedException("Material retired", 422, "MAT-001", null);
            assertEquals(MaterialSyncStatus.REJECTED, materials.sync(report.id(), refused.id()).stockStatus());
            Instant all = Instant.now().plusSeconds(60);
            int asked = attemptsOf(waiting);

            sessionLock.runIfFree(StockSyncRetryServiceImpl.LOCK_KEY, () -> assertEquals(0, stockRetry.retryLinesUnchangedSince(all)));
            assertEquals(asked, attemptsOf(waiting), "Another replica holds the pass: nothing is asked");

            Map<UUID, Integer> before = attemptsPerLine(waiting);
            stockRetry.retryLinesUnchangedSince(all);
            Map<UUID, Integer> afterOne = attemptsPerLine(waiting);
            assertEquals(asked + 1, attemptsOf(waiting), "The pass stops at the first line the warehouse does not answer");
            stockRetry.retryLinesUnchangedSince(all);
            assertEquals(asked + 2, attemptsOf(waiting));
            UUID stoppedAt = waiting.stream().map(MaterialUsageResponse::id).filter(id -> !afterOne.get(id).equals(before.get(id))).findFirst().orElseThrow();
            assertEquals(afterOne.get(stoppedAt), attemptsPerLine(waiting).get(stoppedAt), "The next pass starts after the line the last one stopped at");

            stock.unanswered.clear();
            assertTrue(stockRetry.retryLinesUnchangedSince(all) >= 3);

            Map<UUID, MaterialUsageResponse> lines = linesOf(report.id());
            waiting.forEach(line -> assertEquals(MaterialSyncStatus.SYNCED, lines.get(line.id()).stockStatus()));
            assertEquals(MaterialSyncStatus.REJECTED, lines.get(refused.id()).stockStatus(), "The warehouse said no: asking again says the same");
            assertEquals(1, stock.attemptsOf(refused.materialId()));
            assertEquals(MaterialSyncStatus.PENDING, linesOf(draft.id()).get(drafted.id()).stockStatus());
            assertEquals(0, stock.attemptsOf(drafted.materialId()), "Nothing of a draft leaves the warehouse");
            waiting.forEach(line -> assertEquals(1, stock.outputs.stream().filter(output -> output.materialId().equals(line.materialId())).count()));
        } finally {
            stock.reset(false);
        }
    }

    private Map<UUID, Integer> attemptsPerLine(List<MaterialUsageResponse> lines) {
        return lines.stream().collect(Collectors.toMap(MaterialUsageResponse::id, line -> stock.attemptsOf(line.materialId())));
    }

    private int attemptsOf(List<MaterialUsageResponse> lines) {
        return lines.stream().mapToInt(line -> stock.attemptsOf(line.materialId())).sum();
    }

    private Map<UUID, MaterialUsageResponse> linesOf(UUID reportId) {
        return materials.findByReport(reportId).stream().collect(Collectors.toMap(MaterialUsageResponse::id, Function.identity()));
    }

    private static void awaitUntil(java.util.function.BooleanSupplier condition) throws InterruptedException {
        for (int tries = 0; tries < 200 && !condition.getAsBoolean(); tries++) {
            Thread.sleep(10);
        }
        assertTrue(condition.getAsBoolean());
    }

    /** Un borrador con material que aun no se pidio se borra entero, con sus lineas. */
    @Test
    void aDraftWithMaterialNotYetAskedForIsDeletedWithItsLines() {
        stock.reset(false);
        long ep = randomId();
        UUID team = constructionTeam(ep);
        actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_DELETE);
        DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null));
        materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));

        reports.delete(report.id());

        assertThrows(NotFoundException.class, () -> reports.findById(report.id()));
        assertTrue(materials.findByReport(report.id()).isEmpty());
    }

    /** Con el almacen apagado en el despliegue la linea se apunta sin su copia y se queda pendiente, tambien tras enviar. */
    @Test
    void withTheWarehouseOffTheMaterialStaysPending() {
        stock.reset(false);
        long ep = randomId();
        UUID team = constructionTeam(ep);
        actAs("equipo.jefe", SecurityRoles.PRODUCTION_WRITE);
        DailyReportResponse report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, "Lluvia"));
        MaterialUsageResponse line = materials.add(report.id(), new MaterialUsageRequest(UUID.randomUUID(), UUID.randomUUID(), BigDecimal.ONE, null));
        assertNull(line.materialCode());

        reports.submit(report.id());
        materials.syncReport(report.id());

        assertEquals(MaterialSyncStatus.PENDING, materials.sync(report.id(), line.id()).stockStatus());
        assertTrue(stock.outputs.isEmpty());
    }

    // ------------------------------------------------------------------------------------------------
    // Escrituras idempotentes: la cabecera Idempotency-Key de quien escribe desde la obra
    // ------------------------------------------------------------------------------------------------

    /** La misma clave crea el parte una vez: el reintento recibe el que se creo. La clave es de quien la manda. */
    @Test
    void aRetryWithTheSameIdempotencyKeyCreatesTheReportOnce() {
        long ep = randomId();
        UUID team = constructionTeam(ep);
        String key = "mobile-" + UUID.randomUUID();
        DailyReportRequest request = new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, "Primera", null);

        DailyReportResponse created = reports.create(request, key);
        // Sin la clave, repetirlo es el 409 de siempre: ese equipo ya tiene parte ese dia.
        assertThrows(ReportRuleException.class, () -> reports.create(request));
        assertEquals(created.id(), reports.create(request, key).id());

        // La misma clave con otro cuerpo no es un reintento: es un error de quien llama, y no escribe nada.
        assertThrows(IdempotencyKeyConflictException.class,
                () -> reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.NIGHT, team, ep, "Primera", null), key));

        // De otra persona es otra peticion: corre entera, y choca con el parte que ya existe.
        actAsSupervisor();
        assertThrows(ReportRuleException.class, () -> reports.create(request, key));

        assertThrows(ValidationException.class, () -> reports.create(request, "con espacio"));
    }

    /** Lo que mas duele duplicar: los metros de un canton. Con la clave, el reintento devuelve la linea que ya hizo. */
    @Test
    void aRetryOfMetresOnAWireRunRecordsThemOnce() throws Exception {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        profilesWithFoundation(track, ep, 1);
        WireRunResponse run = wireRuns.create(new WireRunRequest("C-01", track, BigDecimal.ZERO, new BigDecimal("1000"), null, null));
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        String key = "mobile-" + UUID.randomUUID();
        ProgressEntriesRequest metres = new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("600"), null);

        ProgressEntryResponse first = reports.addEntries(report, metres, key).getFirst();
        // 600 + 600 no caben en 1000: sin la clave, el reintento seria un PRG-001.
        assertThrows(ProgressRuleException.class, () -> reports.addEntries(report, metres));
        // El mismo cuerpo con otros ceros es la misma peticion.
        List<ProgressEntryResponse> again = reports.addEntries(report,
                new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("600.000"), null), key);
        assertEquals(List.of(first.id()), again.stream().map(ProgressEntryResponse::id).toList());
        assertEquals(1, reports.findById(report).entries().size());

        assertThrows(IdempotencyKeyConflictException.class, () -> reports.addEntries(report,
                new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("100"), null), key));

        // Dos a la vez con la misma clave: la segunda espera a la primera y recibe lo mismo.
        String both = "mobile-" + UUID.randomUUID();
        ProgressEntriesRequest more = new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("300"), null);
        List<Throwable> failures = runAtOnce(() -> reports.addEntries(report, more, both), () -> reports.addEntries(report, more, both));
        assertTrue(failures.isEmpty(), () -> "Neither fails: " + failures);
        assertEquals(2, reports.findById(report).entries().size());

        // Un reintento no exige que el parte siga en borrador: devuelve lo que hizo.
        reports.submit(report);
        assertEquals(first.id(), reports.addEntries(report, metres, key).getFirst().id());
        assertThrows(ReportRuleException.class, () -> reports.addEntries(report, metres, "mobile-" + UUID.randomUUID()));
    }

    /** Una escritura rechazada se lleva su clave al revertir: el reintento corre como una peticion nueva. */
    @Test
    void aRejectedWriteLeavesItsIdempotencyKeyFree() {
        long ep = randomId();
        long track = randomId();
        UUID team = constructionTeam(ep);
        profilesWithFoundation(track, ep, 1);
        WireRunResponse run = wireRuns.create(new WireRunRequest("C-01", track, BigDecimal.ZERO, new BigDecimal("1000"), null, null));
        UUID report = reports.create(new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null)).id();
        String key = "mobile-" + UUID.randomUUID();
        ProgressEntriesRequest tooMany = new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("1500"), null);

        assertThrows(ProgressRuleException.class, () -> reports.addEntries(report, tooMany, key));
        // Ni un reintento con respuesta guardada ni un IDEM-001: la regla se comprueba otra vez.
        assertThrows(ProgressRuleException.class, () -> reports.addEntries(report, tooMany, key));
        // Y la clave sigue libre para la peticion corregida.
        assertEquals(1, reports.addEntries(report,
                new ProgressEntriesRequest("MESSENGER_STRINGING", null, run.id(), new BigDecimal("400"), null), key).size());
    }

    /** El material de un parte se apunta una vez por clave, y una clave vieja se olvida. */
    @Test
    void aRetryOfAMaterialLineWritesItOnceAndOldKeysAreForgotten() {
        long ep = randomId();
        UUID team = constructionTeam(ep);
        DailyReportRequest reportRequest = new DailyReportRequest(LocalDate.now(), WorkShift.DAY, team, ep, null, null);
        String reportKey = "mobile-" + UUID.randomUUID();
        UUID report = reports.create(reportRequest, reportKey).id();
        String key = "mobile-" + UUID.randomUUID();
        UUID material = UUID.randomUUID();
        UUID warehouse = UUID.randomUUID();

        MaterialUsageResponse line = materials.add(report, new MaterialUsageRequest(material, warehouse, new BigDecimal("12.5"), null), key);
        assertEquals(line.id(), materials.add(report, new MaterialUsageRequest(material, warehouse, new BigDecimal("12.500000"), null), key).id());
        assertEquals(1, materials.findByReport(report).size());
        assertThrows(IdempotencyKeyConflictException.class,
                () -> materials.add(report, new MaterialUsageRequest(material, warehouse, BigDecimal.ONE, null), key));

        // Quitada la linea, el reintento dice que ya no existe: no la vuelve a crear.
        materials.delete(report, line.id());
        assertThrows(NotFoundException.class, () -> materials.add(report, new MaterialUsageRequest(material, warehouse, new BigDecimal("12.5"), null), key));

        // Pasado el plazo la clave se olvida, y un reintento es una peticion nueva: choca con el parte que ya existe.
        jdbc.update("update idempotent_request set created_at = now() - interval '31 days' where idempotency_key = ?", reportKey);
        assertTrue(idempotencyPurge.purge() >= 1);
        assertThrows(ReportRuleException.class, () -> reports.create(reportRequest, reportKey));
        // Las recientes siguen: la del material no se ha tocado.
        assertEquals(1, jdbc.queryForObject("select count(*) from idempotent_request where idempotency_key = ?", Integer.class, key));
    }

    private UUID constructionTeam(long executionPackageId) {
        return constructionTeam(executionPackageId, "equipo.jefe");
    }

    private UUID constructionTeam(long executionPackageId, String leaderUsername) {
        UUID id = UUID.randomUUID();
        Map<String, Object> values;
        try {
            values = new HashMap<>(teamExample("updated").values());
        } catch (IOException unreadable) {
            throw new IllegalStateException(unreadable);
        }
        values.put("discipline", "CONSTRUCTION");
        values.put("code", "CT-" + id.toString().substring(0, 8));
        values.put("executionPackageIds", List.of(executionPackageId));
        // Cada equipo, con su propia gente: los ids del ejemplo se repetirian entre equipos.
        Map<String, Object> leader = new HashMap<>((Map<String, Object>) values.get("leader"));
        leader.put("personId", UUID.randomUUID().toString());
        leader.put("username", leaderUsername);
        values.put("leader", leader);
        List<Map<String, Object>> members = new ArrayList<>();
        for (Object member : (List<?>) values.get("members")) {
            Map<String, Object> copy = new HashMap<>((Map<String, Object>) member);
            copy.put("personId", UUID.randomUUID().toString());
            copy.put("username", null);
            members.add(copy);
        }
        values.put("members", members);
        values.put("supervisor", null);
        values.put("chiefSupervisor", null);
        // Y con sus propios vehiculos, que la flota conoce: los ids del ejemplo tambien se repetirian.
        List<Map<String, Object>> vehicles = new ArrayList<>();
        for (String prefix : List.of("RR", "VAN")) {
            UUID vehicleId = fleetVehicle(prefix, true);
            Map<String, Object> vehicle = new HashMap<>();
            vehicle.put("id", vehicleId.toString());
            vehicle.put("code", fleetVehicle(vehicleId).code());
            vehicle.put("main", vehicles.isEmpty());
            vehicles.add(vehicle);
        }
        values.put("vehicles", vehicles);
        values.put("defaultVehicle", Map.of("id", vehicles.getFirst().get("id"), "code", vehicles.getFirst().get("code")));
        handle(RESOURCES, new IncomingEvent("team", id.toString(), "created", values), null);
        return id;
    }

    /** Perfiles con cimentacion en una via de un paquete, en orden; devuelve sus ids de elemento. */
    private List<UUID> profilesWithFoundation(long track, long executionPackageId, int count) {
        List<UUID> ids = new ArrayList<>();
        for (int index = 1; index <= count; index++) {
            long source = randomId();
            handle(CONFIGURATION, profile(source, "P-" + index, track, executionPackageId, String.valueOf(index * 50), index,
                    Map.of("foundation", Map.of("id", 1, "code", "M1"))), null);
            ids.add(element(WorkElementType.PROFILE, source).getId());
        }
        return ids;
    }

    private List<ProgressEntryResponse> add(UUID report, String activityCode, UUID elementId) {
        return reports.addEntries(report, new ProgressEntriesRequest(activityCode, List.of(elementId), null, null, null));
    }

    private static ActivityProgressResponse activity(ProgressSummaryResponse summary, String code) {
        return summary.activities().stream().filter(activity -> activity.activityCode().equals(code)).findFirst().orElseThrow();
    }

    private static ProductionDashboardResponse.ActivityProgress activity(ProductionDashboardResponse panel, String code) {
        return panel.activities().stream().filter(activity -> activity.code().equals(code)).findFirst().orElseThrow();
    }

    private static BigDecimal sumOf(ProductionDashboardResponse.ActivityProgress activity,
                                    Function<ProductionDashboardResponse.MonthlyWork, BigDecimal> figure) {
        return activity.months().stream().map(figure).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private TrackProgressResponse.Cell cell(long track, UUID elementId, String activityCode) {
        return progress.track(track).elements().stream().filter(element -> element.id().equals(elementId)).findFirst().orElseThrow()
                .cells().get(activityCode);
    }

    private List<DomainEvent> eventsOf(UUID reportId) {
        return List.copyOf(events.published).stream().filter(event -> event.entityId().equals(reportId.toString())).toList();
    }

    private List<DomainEvent> milestonesOf(long executionPackageId) {
        return List.copyOf(events.published).stream()
                .filter(event -> event.entityName().equals("milestone") && Long.valueOf(executionPackageId).equals(event.values().get("executionPackageId")))
                .toList();
    }

    private static void actAs(String username, String... roles) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject(UUID.randomUUID().toString())
                .claim("preferred_username", username).build();
        List<SimpleGrantedAuthority> authorities = java.util.Arrays.stream(roles).map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, authorities, username));
    }

    private static void actAsSupervisor() {
        actAs("produccion.responsable", SecurityRoles.PRODUCTION_WRITE, SecurityRoles.PRODUCTION_SUPERVISE);
    }

    /** Lanza las dos tareas a la vez, cada una en su hilo, y devuelve lo que fallo. */
    private static List<Throwable> runAtOnce(Runnable first, Runnable second) throws Exception {
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        for (Runnable task : List.of(first, second)) {
            threads.add(Thread.ofPlatform().start(() -> {
                try {
                    start.await();
                    task.run();
                } catch (Throwable failure) {
                    failures.add(failure);
                }
            }));
        }
        start.countDown();
        for (Thread thread : threads) {
            thread.join(30_000);
        }
        return failures;
    }

    /** Un id que no choca con los de otros casos ni con los de otra ejecucion sobre la misma base. */
    private static long randomId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, Long.MAX_VALUE / 4);
    }

    /**
     * El almacen simulado: apagado salvo que un caso lo encienda, apunta las salidas que se le piden y falla como
     * se le diga la proxima vez.
     */
    static final class FakeStockClient implements StockClient {
        record Output(UUID materialId, UUID warehouseId, UUID projectId, BigDecimal quantity, String externalReference, String notes,
                      StockClient.StockOrigin origin, String idempotencyKey) {
        }

        final List<Output> outputs = Collections.synchronizedList(new ArrayList<>());
        final Map<String, UUID> projects = new java.util.concurrent.ConcurrentHashMap<>();
        volatile boolean enabled;
        volatile RuntimeException next;
        /** Caido del todo: cada salida falla, y se cuentan las que se intentan. */
        volatile boolean down;
        final java.util.concurrent.atomic.AtomicInteger attempts = new java.util.concurrent.atomic.AtomicInteger();
        /** Las salidas pedidas de cada material, salgan o no. */
        final Map<UUID, Integer> attemptsByMaterial = new java.util.concurrent.ConcurrentHashMap<>();
        /** Los materiales para los que el circuito esta abierto: ni se llama. */
        final Set<UUID> notCalled = java.util.concurrent.ConcurrentHashMap.newKeySet();
        /** Cuantas veces se ha buscado cada proyecto. */
        final Map<String, Integer> projectLookups = new java.util.concurrent.ConcurrentHashMap<>();
        /** Los materiales para los que el almacen no contesta. */
        final Set<UUID> unanswered = java.util.concurrent.ConcurrentHashMap.newKeySet();
        /** El material cuya salida se queda esperando hasta que se suelte {@code hang}, y entonces sale. */
        volatile UUID hangOn;
        volatile CountDownLatch hang = new CountDownLatch(1);
        /** Lo que hace cada salida de un material segun su numero de intento (esperar, fallar...); sin guion, lo de siempre. */
        final Map<UUID, java.util.function.IntConsumer> script = new java.util.concurrent.ConcurrentHashMap<>();

        int attemptsOf(UUID materialId) {
            return attemptsByMaterial.getOrDefault(materialId, 0);
        }

        void reset(boolean on) {
            attemptsByMaterial.clear();
            script.clear();
            unanswered.clear();
            notCalled.clear();
            projectLookups.clear();
            hang.countDown();
            hangOn = null;
            hang = new CountDownLatch(1);
            enabled = on;
            next = null;
            down = false;
            attempts.set(0);
            outputs.clear();
            projects.clear();
        }

        @Override
        public boolean isEnabled() {
            return enabled;
        }

        @Override
        public Optional<StockMaterial> findMaterialById(UUID materialId) {
            return Optional.of(new StockMaterial(materialId, "HA-25", "Hormigon HA-25", "m3", true));
        }

        @Override
        public Optional<UUID> findProjectIdByCode(String code) {
            projectLookups.merge(code, 1, Integer::sum);
            return Optional.ofNullable(projects.get(code));
        }

        @Override
        public void output(UUID materialId, UUID warehouseId, UUID projectId, BigDecimal quantity, String externalReference, String notes,
                           StockClient.StockOrigin origin, String idempotencyKey) {
            if (notCalled.contains(materialId)) {
                throw new com.alejandro.mtoproduction.application.exception.StockNotCalledException("mto-stock was not called: its circuit is open", null);
            }
            attempts.incrementAndGet();
            int attempt = attemptsByMaterial.merge(materialId, 1, Integer::sum);
            java.util.function.IntConsumer scripted = script.get(materialId);
            if (scripted != null) {
                scripted.accept(attempt);
            }
            if (materialId.equals(hangOn)) {
                hangOn = null;
                try {
                    hang.await(10, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
            if (down || unanswered.contains(materialId)) {
                throw new StockUnavailableException("mto-stock is unavailable");
            }
            RuntimeException failure = next;
            if (failure != null) {
                next = null;
                throw failure;
            }
            outputs.add(new Output(materialId, warehouseId, projectId, quantity, externalReference, notes, origin, idempotencyKey));
        }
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
