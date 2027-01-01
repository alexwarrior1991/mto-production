package com.alejandro.mtoproduction.infrastructure.messaging;

import com.alejandro.mtoproduction.application.dto.messaging.InboxMessageCommand;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventMessage;
import com.alejandro.mtoproduction.application.dto.messaging.MasterDataChangedEvent;
import com.alejandro.mtoproduction.application.dto.messaging.MasterDataChangedMessage;
import com.alejandro.mtoproduction.application.dto.messaging.MasterDataOperation;
import com.alejandro.mtoproduction.application.dto.messaging.MessageActor;
import com.alejandro.mtoproduction.application.service.IncomingEventProcessor;
import com.alejandro.mtoproduction.configuration.messaging.MessagePayloadSignatureVerifier;
import com.alejandro.mtoproduction.configuration.messaging.MessageSignatureMode;
import com.alejandro.mtoproduction.configuration.messaging.MessageSignatureProperties;
import com.alejandro.mtoproduction.configuration.rabbitmq.ConsumerQueueProperties;
import com.alejandro.mtoproduction.configuration.rabbitmq.MasterDataRabbitProperties;
import com.alejandro.mtoproduction.configuration.rabbitmq.ProductionEventsProperties;
import com.alejandro.mtoproduction.configuration.rabbitmq.RabbitMqConfiguration;
import com.alejandro.mtoproduction.configuration.rabbitmq.ResourcesRabbitProperties;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.MasterDataEventConsumer;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.MasterDataRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ProductionRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ResourcesEventConsumer;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ResourcesSourceRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.SourceMessageHeaders;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.MessageConverter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Los consumidores de los datos maestros de {@code mto-configuration} y de los equipos de
 * {@code mto-resources}, su topologia, los ejemplos que versiona cada productor leidos por el canal, y los
 * nombres del canal propio.
 */
class MessagingLayerTest {

    private final IncomingEventProcessor processor = mock(IncomingEventProcessor.class);
    private final MessagePayloadSignatureVerifier verifier =
            new MessagePayloadSignatureVerifier(new MessageSignatureProperties(null, MessageSignatureMode.OPTIONAL));
    private final ResourcesEventConsumer resources = new ResourcesEventConsumer(processor, verifier);
    private final MasterDataEventConsumer masterData = new MasterDataEventConsumer(processor, verifier);

    @Test
    void aTeamEventOfResourcesReachesTheInboxWithItsSequenceNumber() {
        IncomingEventMessage message = message("mto-resources", new IncomingEvent("team", UUID.randomUUID().toString(), "updated", Map.of()));

        resources.onResourcesEvent(message, raw(42L));

        ArgumentCaptor<InboxMessageCommand> command = ArgumentCaptor.forClass(InboxMessageCommand.class);
        verify(processor).process(command.capture(), any());
        assertEquals("mto-resources", command.getValue().sourceService());
        assertEquals(message.operationId().toString(), command.getValue().messageId());
        assertEquals(42L, command.getValue().sequenceNumber());
    }

    @Test
    void whatComesFromAnotherServiceOrWithoutDataGoesToTheDeadLetterQueue() {
        IncomingEvent event = new IncomingEvent("team", UUID.randomUUID().toString(), "updated", Map.of());
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> resources.onResourcesEvent(message("mto-stock", event), raw(1L)));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> resources.onResourcesEvent(message("mto-resources", null), raw(1L)));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> resources.onResourcesEvent(
                message("mto-resources", new IncomingEvent("team", "1", " ", Map.of())), raw(1L)));
        verify(processor, never()).process(any(), any());
    }

    /**
     * Un perfil de mto-configuration entra por el mismo inbox, con su emisor y su secuencia, y llega al
     * despachador como un evento cuya operacion, en minusculas, hace de {@code eventName}.
     */
    @Test
    void aProfileOfConfigurationReachesTheInboxWithItsOperationAsTheEventName() {
        MasterDataChangedMessage message = masterDataMessage("mto-configuration",
                new MasterDataChangedEvent("profile", "6802", MasterDataOperation.DELETED, Map.of("id", 6802)));

        masterData.onMasterDataChanged(message, raw(1842L));

        ArgumentCaptor<InboxMessageCommand> command = ArgumentCaptor.forClass(InboxMessageCommand.class);
        ArgumentCaptor<IncomingEventMessage> delivered = ArgumentCaptor.forClass(IncomingEventMessage.class);
        verify(processor).process(command.capture(), delivered.capture());
        assertEquals("mto-configuration", command.getValue().sourceService());
        assertEquals(message.operationId().toString(), command.getValue().messageId());
        assertEquals(1842L, command.getValue().sequenceNumber());
        assertEquals("profile", command.getValue().aggregateType());
        assertEquals("6802", command.getValue().aggregateId());
        assertEquals("deleted", delivered.getValue().data().eventName());
        assertEquals(6802, delivered.getValue().data().values().get("id"));
    }

    @Test
    void masterDataFromAnotherServiceOrWithoutEntityOrOperationGoesToTheDeadLetterQueue() {
        MasterDataChangedEvent event = new MasterDataChangedEvent("profile", "77", MasterDataOperation.UPDATED, Map.of());

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> masterData.onMasterDataChanged(masterDataMessage("mto-stock", event),
                raw(1L)), "Another origin");
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> masterData.onMasterDataChanged(masterDataMessage("mto-configuration",
                null), raw(1L)), "Without data");
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> masterData.onMasterDataChanged(masterDataMessage("mto-configuration",
                new MasterDataChangedEvent(" ", "77", MasterDataOperation.UPDATED, Map.of())), raw(1L)), "Without entity");
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> masterData.onMasterDataChanged(masterDataMessage("mto-configuration",
                new MasterDataChangedEvent("profile", "77", null, Map.of())), raw(1L)), "Without operation");
        verify(processor, never()).process(any(), any());
    }

    /**
     * Sin decir nada, las dos colas y sus DLQ se declaran clasicas, sin {@code x-queue-type} ni
     * {@code x-delivery-limit}: un argumento de mas haria que el broker rechazase la redeclaracion de una cola
     * ya creada y se cayese toda la topologia.
     */
    @Test
    void byDefaultTheTwoQueuesAndTheirDeadLettersAreClassic() {
        RabbitMqConfiguration topology = topology();

        assertEquals(Map.of(ResourcesSourceRabbitMqNames.ARG_DEAD_LETTER_EXCHANGE, "mto.production.resources.queue.dlx",
                        ResourcesSourceRabbitMqNames.ARG_DEAD_LETTER_ROUTING_KEY, "mto.production.resources.queue.dlq"),
                topology.resourcesQueue().getArguments());
        assertEquals(Map.of(ResourcesSourceRabbitMqNames.ARG_DEAD_LETTER_EXCHANGE, "mto.production.master-data.queue.dlx",
                        ResourcesSourceRabbitMqNames.ARG_DEAD_LETTER_ROUTING_KEY, "mto.production.master-data.queue.dlq"),
                topology.masterDataQueue().getArguments());
        for (Queue deadLetters : List.of(topology.resourcesDeadLetterQueue(), topology.masterDataDeadLetterQueue())) {
            assertEquals(Map.of(), deadLetters.getArguments(), deadLetters.getName());
        }
    }

    /**
     * Con {@code app.rabbitmq.queues.type=quorum}, que es como corre en OpenShift, las dos colas son quorum con su
     * limite de entregas (5, o el que se diga) y sus DLQ tambien, sin limite; un limite por debajo de 1 no vale.
     */
    @Test
    void withQuorumTheTwoQueuesCarryTheirDeliveryLimitAndTheirDeadLettersAreQuorumToo() {
        RabbitMqConfiguration topology = topology(new ConsumerQueueProperties(ConsumerQueueProperties.QueueType.QUORUM, null));

        for (Queue queue : List.of(topology.resourcesQueue(), topology.masterDataQueue())) {
            assertEquals("quorum", queue.getArguments().get("x-queue-type"), queue.getName());
            assertEquals(ConsumerQueueProperties.DEFAULT_DELIVERY_LIMIT, queue.getArguments().get("x-delivery-limit"), queue.getName());
            assertEquals(queue.getName() + ".dlx", queue.getArguments().get(ResourcesSourceRabbitMqNames.ARG_DEAD_LETTER_EXCHANGE));
        }
        for (Queue deadLetters : List.of(topology.resourcesDeadLetterQueue(), topology.masterDataDeadLetterQueue())) {
            assertEquals(Map.of("x-queue-type", "quorum"), deadLetters.getArguments(), deadLetters.getName());
        }
        assertEquals(3, topology(new ConsumerQueueProperties(ConsumerQueueProperties.QueueType.QUORUM, 3))
                .masterDataQueue().getArguments().get("x-delivery-limit"));
        assertThrows(IllegalArgumentException.class, () -> new ConsumerQueueProperties(ConsumerQueueProperties.QueueType.QUORUM, 0));
    }

    /** La cola de los datos maestros es de este servicio, atada al exchange de mto-configuration con todo lo suyo. */
    @Test
    void theQueueOfTheMasterDataIsBoundToEverythingOfConfigurationWithItsDeadLetter() {
        RabbitMqConfiguration topology = topology();

        Queue queue = topology.masterDataQueue();
        assertEquals(MasterDataRabbitMqNames.PRODUCTION_MASTER_DATA_QUEUE, queue.getName());
        assertEquals("mto.production.master-data.queue", queue.getName());
        assertEquals("mto.master-data.exchange", topology.masterDataExchange().getName());
        assertTrue(topology.masterDataExchange().isDurable());
        Binding binding = topology.masterDataBinding(queue, topology.masterDataExchange());
        assertEquals("mto.master-data.#", binding.getRoutingKey());
        assertEquals("mto.master-data.exchange", binding.getExchange());
        Binding deadLetter = topology.masterDataDeadLetterBinding(topology.masterDataDeadLetterQueue(),
                topology.masterDataDeadLetterExchange());
        assertEquals("mto.production.master-data.queue.dlq", deadLetter.getDestination());
        assertEquals("mto.production.master-data.queue.dlx", deadLetter.getExchange());
    }

    /** La de mto-resources, atada a su exchange solo con sus equipos y sus vehiculos: dos bindings de la misma cola. */
    @Test
    void theQueueOfResourcesIsBoundOnlyToItsTeamsAndItsVehicles() {
        RabbitMqConfiguration topology = topology();

        Queue queue = topology.resourcesQueue();
        assertEquals("mto.production.resources.queue", queue.getName());
        assertEquals("mto.resources.exchange", topology.resourcesExchange().getName());
        Binding binding = topology.resourcesBinding(queue, topology.resourcesExchange());
        assertEquals("mto.resources.team.*", binding.getRoutingKey());
        assertEquals("mto.resources.exchange", binding.getExchange());
        Binding vehicles = topology.resourcesVehicleBinding(queue, topology.resourcesExchange());
        assertEquals("mto.resources.vehicle.*", vehicles.getRoutingKey());
        assertEquals("mto.resources.exchange", vehicles.getExchange());
        assertEquals(queue.getName(), vehicles.getDestination());
    }

    /**
     * Los ejemplos que versiona mto-configuration ({@code docs/messaging/examples/} de alli, copiados en
     * {@code contracts/mto-configuration/}) se leen con el convertidor del canal: el sobre, la operacion y los
     * decimales como numeros.
     */
    @Test
    void theExamplesOfConfigurationAreReadByTheConverterOfTheChannel() throws IOException {
        for (String entity : List.of("profile", "cantilever", "disconnector", "section-insulator", "track", "execution-package")) {
            MasterDataChangedMessage message = read("/contracts/mto-configuration/master-data-" + entity + "-updated.json",
                    MasterDataChangedMessage.class);

            assertEquals("mto-configuration", message.origin(), entity);
            assertEquals(MasterDataOperation.UPDATED, message.data().operation(), entity);
            assertEquals(entity, message.data().entityName());
            assertEquals("updated", message.toIncomingEvent().data().eventName());
        }

        IncomingEvent profile = read("/contracts/mto-configuration/master-data-profile-updated.json", MasterDataChangedMessage.class)
                .toIncomingEvent().data();
        assertEquals(0, new BigDecimal("68205.000").compareTo(new BigDecimal(profile.values().get("kp").toString())));
        assertInstanceOf(Map.class, profile.values().get("track"));
        assertInstanceOf(List.class, profile.values().get("cantilevers"));
    }

    /**
     * Y los de mto-resources ({@code contracts/mto-resources/}): un equipo con su disciplina, su jefe, sus linemen
     * y sus vehiculos, y un vehiculo de la flota con su modelo.
     */
    @Test
    void theExamplesOfResourcesAreReadByTheConverterOfTheChannel() throws IOException {
        for (String event : List.of("created", "updated", "deactivated")) {
            IncomingEventMessage message = read("/contracts/mto-resources/team-" + event + ".json", IncomingEventMessage.class);

            assertEquals("mto-resources", message.origin(), event);
            assertEquals("team", message.data().entityName());
            assertEquals(event, message.data().eventName());
            assertTrue(message.data().values().containsKey("discipline"), event);
            assertTrue(message.data().values().containsKey("code"), event);
            assertInstanceOf(List.class, message.data().values().get("vehicles"), event);

            IncomingEventMessage vehicle = read("/contracts/mto-resources/vehicle-" + event + ".json", IncomingEventMessage.class);
            assertEquals("mto-resources", vehicle.origin(), event);
            assertEquals("vehicle", vehicle.data().entityName());
            assertEquals(event, vehicle.data().eventName());
            assertTrue(vehicle.data().values().containsKey("code"), event);
            assertInstanceOf(Map.class, vehicle.data().values().get("type"), event);
        }
    }

    @Test
    void theOwnEventsGoToTheirExchangeWithTheirRoutingKeyAndType() {
        assertEquals("mto.production.exchange", ProductionRabbitMqNames.PRODUCTION_EXCHANGE);
        assertEquals("mto.production.exchange", topology().productionExchange().getName());
        assertEquals("mto.production.daily-report.submitted", ProductionRabbitMqNames.routingKey("daily-report", "submitted"));
        assertEquals("PRODUCTION_DAILY_REPORT_APPROVED", ProductionRabbitMqNames.eventType("daily-report", "approved"));
        assertEquals("mto.production.milestone.reached", ProductionRabbitMqNames.routingKey("milestone", "reached"));
    }

    private <T> T read(String resource, Class<T> type) throws IOException {
        MessageConverter converter = topology().incomingEventMessageConverter(JsonMapper.builder().build());
        MessageProperties properties = new MessageProperties();
        properties.setInferredArgumentType(type);
        byte[] body;
        try (InputStream json = MessagingLayerTest.class.getResourceAsStream(resource)) {
            body = Objects.requireNonNull(json, resource).readAllBytes();
        }
        return type.cast(converter.fromMessage(new Message(body, properties)));
    }

    private static RabbitMqConfiguration topology() {
        return topology(new ConsumerQueueProperties(null, null));
    }

    private static RabbitMqConfiguration topology(ConsumerQueueProperties queues) {
        return new RabbitMqConfiguration(new ResourcesRabbitProperties(null, null, null, null, null, null, null),
                new MasterDataRabbitProperties(null, null, null, null, null, null), new ProductionEventsProperties(null), queues);
    }

    private static MasterDataChangedMessage masterDataMessage(String origin, MasterDataChangedEvent event) {
        return new MasterDataChangedMessage(UUID.randomUUID(), "profile-6802", origin, Instant.now(),
                "MASTER_DATA_PROFILE_UPDATED", event, "hash", MessageActor.of("u-1", "config.editor"), "corr-1");
    }

    private static IncomingEventMessage message(String origin, IncomingEvent event) {
        return new IncomingEventMessage(UUID.randomUUID(), "team-1", origin, Instant.now(), "RESOURCES_TEAM_UPDATED", event, "hash",
                MessageActor.of("u-1", "recursos.gestor"), "corr-1");
    }

    private static Message raw(Long sequenceNumber) {
        MessageProperties properties = new MessageProperties();
        properties.setMessageId(UUID.randomUUID().toString());
        properties.setHeader(SourceMessageHeaders.SEQUENCE_NUMBER, sequenceNumber);
        properties.setHeader(SourceMessageHeaders.EVENT_TYPE, "RESOURCES_TEAM_UPDATED");
        return new Message("{}".getBytes(StandardCharsets.UTF_8), properties);
    }
}
