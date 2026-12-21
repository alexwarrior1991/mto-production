package com.alejandro.mtoproduction.infrastructure.messaging;

import com.alejandro.mtoproduction.application.dto.messaging.AsynchronousMessage;
import com.alejandro.mtoproduction.application.dto.messaging.DomainEvent;
import com.alejandro.mtoproduction.application.dto.messaging.MessageActor;
import com.alejandro.mtoproduction.application.service.impl.ProductionEvents;
import com.alejandro.mtoproduction.infrastructure.messaging.outbox.AsynchronousMessageFactory;
import com.alejandro.mtoproduction.infrastructure.messaging.outbox.AsynchronousMessageHashService;
import com.alejandro.mtoproduction.infrastructure.messaging.outbox.MessageContextResolver;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ProductionRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportVehicle;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProductionTeam;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.TeamPerson;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Los ejemplos de {@code docs/messaging/examples} son el contrato tal como lo ven los consumidores:
 * {@code mto-notification} los copia como fixtures. Un ejemplo escrito a mano se desalinea del codigo sin
 * que nadie lo note; este test lo evita construyendo cada mensaje con {@link ProductionEvents} y la factoria
 * real y comparandolo con el fichero, salvo las dos claves que cambian en cada ejecucion (la fecha y, con
 * ella, la huella), que se comprueban aparte.
 *
 * <p>Un evento nuevo o una clave nueva cambian el ejemplo en el mismo commit. Para regenerarlos:
 * {@code MESSAGING_EXAMPLES_WRITE=true ./mvnw test -Dtest=MessagingContractExamplesTest}, y se revisa el
 * diff como cualquier cambio de contrato.</p>
 */
class MessagingContractExamplesTest {

    private static final Path EXAMPLES = Path.of("docs", "messaging", "examples");

    private static final boolean WRITE = "true".equalsIgnoreCase(System.getenv("MESSAGING_EXAMPLES_WRITE"));

    private static final Instant CREATION_DATE = Instant.parse("2026-12-04T05:30:00Z");

    private static final MessageActor FOREMAN = MessageActor.of("6f1b1c8e-0000-4000-8000-000000000061", "produccion.encargado");
    private static final MessageActor MANAGER = MessageActor.of("6f1b1c8e-0000-4000-8000-000000000062", "produccion.responsable");
    private static final String REQUEST_CORRELATION_ID = "8c3b8c1a-1111-4222-8333-666666666666";

    private final ObjectMapper objectMapper = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    private final AsynchronousMessageHashService hashService = new AsynchronousMessageHashService(objectMapper);

    @Test
    void dailyReportSubmitted() throws IOException {
        DailyReport report = report();
        report.setStatus(DailyReportStatus.SUBMITTED);
        report.setSubmittedBy("produccion.encargado");
        check("daily-report-submitted.json", "b1000000-0000-4000-8000-000000000001", FOREMAN,
                ProductionEvents.dailyReport(report, 12, 5, new BigDecimal("40.00"), vehicles(report), ProductionEvents.SUBMITTED));
    }

    @Test
    void dailyReportApproved() throws IOException {
        DailyReport report = report();
        report.setStatus(DailyReportStatus.APPROVED);
        report.setSubmittedBy("produccion.encargado");
        report.setApprovedBy("produccion.responsable");
        check("daily-report-approved.json", "b1000000-0000-4000-8000-000000000002", MANAGER,
                ProductionEvents.dailyReport(report, 12, 5, new BigDecimal("40.00"), vehicles(report), ProductionEvents.APPROVED));
    }

    /** Rechazado vuelve a borrador con su motivo: es lo que lee el jefe del equipo, a quien va el aviso. */
    @Test
    void dailyReportRejected() throws IOException {
        DailyReport report = report();
        report.setStatus(DailyReportStatus.DRAFT);
        report.setIncidents("Lluvia desde las 03:00");
        report.setRejectedBy("produccion.responsable");
        report.setRejectionReason("Faltan los macizos del poste 68-2.05 al 68-2.11");
        check("daily-report-rejected.json", "b1000000-0000-4000-8000-000000000003", MANAGER,
                ProductionEvents.dailyReport(report, 12, 4, new BigDecimal("30.50"), vehicles(report), ProductionEvents.REJECTED));
    }

    /** Una actividad terminada en una via. */
    @Test
    void milestoneReachedOnATrack() throws IOException {
        check("milestone-reached-track.json", "b1000000-0000-4000-8000-000000000004", FOREMAN,
                ProductionEvents.milestone(ProductionEvents.SCOPE_TRACK, 52L, 5L, activity("FOUNDATION_CONCRETE", "Hormigonado de macizo",
                        WorkScope.PROFILE), new BigDecimal("184"), report()));
    }

    /** Y en un paquete entero: sin via, y en metros si la actividad se mide sobre cantones. */
    @Test
    void milestoneReachedOnAPackage() throws IOException {
        check("milestone-reached-package.json", "b1000000-0000-4000-8000-000000000005", FOREMAN,
                ProductionEvents.milestone(ProductionEvents.SCOPE_PACKAGE, null, 5L, activity("CONTACT_WIRE_STRINGING",
                        "Tendido de hilo de contacto", WorkScope.WIRE_RUN), new BigDecimal("18400.000"), report()));
    }

    // ------------------------------------------------------------------------------ fixtures

    private static DailyReport report() {
        DailyReport report = DailyReport.builder()
                .code("PR-000042")
                .reportDate(LocalDate.parse("2026-12-03"))
                .shift(WorkShift.NIGHT)
                .team(team())
                .executionPackageId(5L)
                .build();
        ReflectionTestUtils.setField(report, "id", UUID.fromString("e0000000-0000-4000-8000-000000000042"));
        return report;
    }

    /** Con que se trabajo: el vehiculo principal del equipo y una furgoneta. */
    private static List<DailyReportVehicle> vehicles(DailyReport report) {
        return List.of(
                DailyReportVehicle.builder().report(report).vehicleId(UUID.fromString("f0000000-0000-4000-8000-000000000007"))
                        .vehicleCode("RR-07").vehicleName("Unimog 7").build(),
                DailyReportVehicle.builder().report(report).vehicleId(UUID.fromString("f0000000-0000-4000-8000-000000000002"))
                        .vehicleCode("VAN-02").vehicleName(null).build());
    }

    private static ProductionTeam team() {
        ProductionTeam team = instantiate(ProductionTeam.class);
        ReflectionTestUtils.setField(team, "id", UUID.fromString("d0000000-0000-4000-8000-000000000021"));
        ReflectionTestUtils.setField(team, "code", "C-01");
        ReflectionTestUtils.setField(team, "name", "Construccion 1");
        ReflectionTestUtils.setField(team, "leader", new TeamPerson(UUID.fromString("c0000000-0000-4000-8000-000000000021"), "PER-000021",
                "Itai Golan", "construccion.jefe", "TEAM_LEADER", "6f1b1c8e-0000-4000-8000-000000000061"));
        return team;
    }

    private static WorkActivity activity(String code, String name, WorkScope scope) {
        WorkActivity activity = instantiate(WorkActivity.class);
        activity.setName(name);
        ReflectionTestUtils.setField(activity, "code", code);
        ReflectionTestUtils.setField(activity, "scope", scope);
        return activity;
    }

    private static <T> T instantiate(Class<T> type) {
        try {
            Constructor<T> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    // ------------------------------------------------------------------------------ helpers

    private void check(String fileName, String operationId, MessageActor actor, DomainEvent event) throws IOException {
        MessageContextResolver contextResolver = mock(MessageContextResolver.class);
        when(contextResolver.currentActor()).thenReturn(actor);
        when(contextResolver.currentCorrelationId()).thenReturn(REQUEST_CORRELATION_ID);
        AsynchronousMessageFactory factory = new AsynchronousMessageFactory(hashService, contextResolver, "mto-production");

        AsynchronousMessage<DomainEvent> message = factory.create(UUID.fromString(operationId),
                event.entityName() + "-" + event.entityId(),
                ProductionRabbitMqNames.eventType(event.entityName(), event.eventName()), event);

        Path file = EXAMPLES.resolve(fileName);
        if (WRITE) {
            Files.createDirectories(EXAMPLES);
            Files.writeString(file, pretty(tree(withCreationDate(message, CREATION_DATE)), 0) + "\n");
        }

        assertThat(file).as("el ejemplo %s tiene que estar versionado", fileName).exists();
        assertSameAsExample(message, objectMapper.readTree(Files.readString(file)));
    }

    /**
     * Compara el mensaje con el ejemplo por el texto que viaja de verdad (releido como arbol para
     * que el orden de las claves no cuente), y la huella del ejemplo con la que se obtiene de sus
     * propias siete claves, que es la unica forma de que el ejemplo lleve una huella cierta.
     */
    private void assertSameAsExample(AsynchronousMessage<DomainEvent> message, JsonNode example) {
        ObjectNode produced = tree(message);

        assertThat(Instant.parse(produced.get("creationDate").asText())).isNotNull();
        assertThat(produced.get("messageHash").asText()).matches("[0-9a-f]{64}");

        // La fecha es la de ahora y la huella la incluye: se toman las del ejemplo para comparar lo
        // demas, que es lo que el ejemplo fija.
        produced.put("creationDate", example.get("creationDate").asText());
        produced.put("messageHash", example.get("messageHash").asText());

        assertThat(produced).isEqualTo(example);

        AsynchronousMessage<DomainEvent> asInExample = withCreationDate(message, Instant.parse(example.get("creationDate").asText()));
        assertThat(example.get("messageHash").asText())
                .as("la huella del ejemplo es la de sus siete claves originales, con la fecha del ejemplo")
                .isEqualTo(asInExample.messageHash());
    }

    private AsynchronousMessage<DomainEvent> withCreationDate(AsynchronousMessage<DomainEvent> message, Instant creationDate) {
        AsynchronousMessage<DomainEvent> dated = new AsynchronousMessage<>(message.operationId(), message.referenceId(), message.origin(),
                creationDate, message.eventType(), message.data(), "PENDING", message.actor(), message.correlationId());
        return dated.withMessageHash(hashService.calculate(dated));
    }

    private ObjectNode tree(AsynchronousMessage<DomainEvent> message) {
        return (ObjectNode) objectMapper.readTree(objectMapper.writeValueAsString(message));
    }

    /** Dos espacios, una clave por linea y los elementos de una lista tambien: un diff legible en una revision. */
    private static String pretty(JsonNode node, int depth) {
        String pad = "  ".repeat(depth + 1);
        if (node.isObject()) {
            if (node.isEmpty()) {
                return "{}";
            }
            List<String> fields = new ArrayList<>();
            node.properties().forEach(field -> fields.add(pad + "\"" + field.getKey() + "\": " + pretty(field.getValue(), depth + 1)));
            return "{\n" + String.join(",\n", fields) + "\n" + "  ".repeat(depth) + "}";
        }
        if (node.isArray()) {
            if (node.isEmpty()) {
                return "[]";
            }
            List<String> items = new ArrayList<>();
            node.forEach(item -> items.add(pad + pretty(item, depth + 1)));
            return "[\n" + String.join(",\n", items) + "\n" + "  ".repeat(depth) + "]";
        }
        return node.toString();
    }
}
