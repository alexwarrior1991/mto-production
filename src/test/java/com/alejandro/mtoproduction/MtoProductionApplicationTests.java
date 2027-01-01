package com.alejandro.mtoproduction;

import com.alejandro.mtoproduction.application.service.DomainEventPublisher;
import com.alejandro.mtoproduction.application.service.EntityAuditService;
import com.alejandro.mtoproduction.application.service.InboxMessageService;
import com.alejandro.mtoproduction.application.service.InboxPurgeService;
import com.alejandro.mtoproduction.application.service.ActivityService;
import com.alejandro.mtoproduction.application.service.DailyReportService;
import com.alejandro.mtoproduction.application.service.MaterialUsageService;
import com.alejandro.mtoproduction.application.service.ProductionDashboardService;
import com.alejandro.mtoproduction.application.service.ProgressService;
import com.alejandro.mtoproduction.application.service.StockClient;
import com.alejandro.mtoproduction.application.service.StockSyncRetryService;
import com.alejandro.mtoproduction.application.service.TargetService;
import com.alejandro.mtoproduction.application.service.IncomingEventHandler;
import com.alejandro.mtoproduction.application.service.IncomingEventProcessor;
import com.alejandro.mtoproduction.application.service.TeamService;
import com.alejandro.mtoproduction.application.service.WireRunService;
import com.alejandro.mtoproduction.application.service.WorkElementService;
import com.alejandro.mtoproduction.configuration.scheduling.SchedulingConfiguration;
import com.alejandro.mtoproduction.support.PostgreSQLTestContainer;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El unico arranque entero con Tomcat de verdad: el contexto contra un PostgreSQL real sin sustituir
 * ningun servicio, y la prueba de que las peticiones van en hilos virtuales.
 * Corre con el perfil por defecto ({@code dev}), asi que apaga a mano lo que necesita un broker.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.rabbitmq.enabled=false",
        "app.inbox.purge.enabled=false",
        "app.stock.sync-retry.enabled=false"
})
class MtoProductionApplicationTests extends PostgreSQLTestContainer {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registerPostgreSQLProperties(registry);
    }

    @TestConfiguration
    static class Probes {

        static final AtomicReference<Boolean> REQUEST_ON_VIRTUAL_THREAD = new AtomicReference<>();

        @Bean
        Filter virtualThreadProbe() {
            return (request, response, chain) -> {
                REQUEST_ON_VIRTUAL_THREAD.set(Thread.currentThread().isVirtual());
                chain.doFilter(request, response);
            };
        }
    }

    @Autowired
    private ApplicationContext context;

    @Autowired
    private List<IncomingEventHandler> handlers;

    @LocalServerPort
    private int port;

    @Test
    void everyBusinessServiceIsABean() {
        assertNotNull(context.getBean(SchedulingConfiguration.class), "The pool of the @Scheduled jobs");
        for (Class<?> type : List.of(DomainEventPublisher.class, InboxMessageService.class, InboxPurgeService.class,
                IncomingEventProcessor.class, EntityAuditService.class, WorkElementService.class, TeamService.class,
                ActivityService.class, WireRunService.class, DailyReportService.class, ProgressService.class, ProductionDashboardService.class,
                TargetService.class,
                MaterialUsageService.class, StockSyncRetryService.class, StockClient.class)) {
            assertNotNull(context.getBean(type), type.getSimpleName());
        }
        // De que sale que hay que construir, quien lo construye y con que.
        assertEquals(Set.of("mto-configuration:profile", "mto-configuration:cantilever", "mto-configuration:disconnector",
                        "mto-configuration:section-insulator", "mto-configuration:track", "mto-configuration:execution-package", "mto-resources:team", "mto-resources:vehicle"),
                handlers.stream().map(handler -> handler.sourceService() + ":" + handler.entityName()).collect(Collectors.toSet()));
    }

    /**
     * Lo que una peticion espera una conexion del pool queda por debajo de los 15 s del gateway (el valor por
     * defecto de Hikari son 30 s): pasado, 503 {@code APP-503}.
     */
    @Test
    void aRequestWaitsForAPoolConnectionLessThanTheGatewayWaitsForIt() throws Exception {
        com.zaxxer.hikari.HikariDataSource pool = context.getBean(javax.sql.DataSource.class).unwrap(com.zaxxer.hikari.HikariDataSource.class);

        assertEquals(10_000, pool.getConnectionTimeout());
    }

    @Test
    void requestsRunOnVirtualThreads() throws Exception {
        HttpResponse<String> response = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build()
                .send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/actuator/health")).build(),
                        HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertEquals(Boolean.TRUE, Probes.REQUEST_ON_VIRTUAL_THREAD.get(), "Tomcat on virtual threads");
    }

    /**
     * Una pasada {@code @Scheduled} bloqueada (el relay del outbox esperando al broker) no para a las demas:
     * mientras espera, las demas (la purga del inbox, las metricas del outbox) siguen corriendo, con hilos virtuales y sin
     * ellos. Con el planificador de Boot las dos comparten un hilo (el unico de planificacion del
     * {@code SimpleAsyncTaskScheduler} para los {@code fixedDelay} con hilos virtuales, el unico del pool sin
     * ellos): una pasada que esperaba paraba a todas.
     */
    @Test
    void aBlockedScheduledPassDoesNotStopTheOthersWithVirtualThreadsAndWithout() throws Exception {
        StandardEnvironment defaults = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"))
                .forEach(defaults.getPropertySources()::addLast);
        Integer poolSize = defaults.getProperty("spring.task.scheduling.pool.size", Integer.class);
        assertEquals(4, poolSize, "The default of SPRING_TASK_SCHEDULING_POOL_SIZE");

        for (boolean virtual : List.of(true, false)) {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(TaskSchedulingAutoConfiguration.class))
                    .withUserConfiguration(SchedulingConfiguration.class, ABlockedPassAndABeat.class)
                    .withPropertyValues("spring.threads.virtual.enabled=" + virtual, "spring.task.scheduling.pool.size=" + poolSize)
                    .run(started -> {
                        ABlockedPassAndABeat passes = started.getBean(ABlockedPassAndABeat.class);
                        try {
                            assertTrue(passes.blocked.await(10, TimeUnit.SECONDS), "The blocked pass started");
                            assertTrue(passes.beats.await(10, TimeUnit.SECONDS),
                                    "The beat keeps running while the other pass is blocked, with spring.threads.virtual.enabled=" + virtual);
                            assertEquals(Set.of(virtual), passes.onVirtualThreads, "Virtual threads only with the flag");
                        } finally {
                            passes.release.countDown();
                        }
                    });
        }
    }

    /**
     * Sin {@code @Configuration} a proposito: una clase anidada con ella sustituiria la configuracion de este
     * {@code @SpringBootTest}. {@code @EnableScheduling} basta para que el runner la procese.
     */
    @EnableScheduling
    static class ABlockedPassAndABeat {

        final CountDownLatch blocked = new CountDownLatch(1);
        final CountDownLatch beats = new CountDownLatch(3);
        final CountDownLatch release = new CountDownLatch(1);
        final Set<Boolean> onVirtualThreads = ConcurrentHashMap.newKeySet();

        /** El relay que espera a un broker que no contesta. */
        @Scheduled(fixedDelay = 60_000)
        void blockedPass() throws InterruptedException {
            onVirtualThreads.add(Thread.currentThread().isVirtual());
            blocked.countDown();
            release.await(30, TimeUnit.SECONDS);
        }

        /** El latido: empieza despues de la bloqueada y tiene que repetirse mientras ella espera. */
        @Scheduled(initialDelay = 200, fixedDelay = 50)
        void beat() {
            onVirtualThreads.add(Thread.currentThread().isVirtual());
            beats.countDown();
        }
    }

    /**
     * The deadline of {@code spring.rabbitmq.connection-timeout} reaches the factory the broker is
     * connected with: without it the RabbitMQ client waits 60 s for a host that does not route. No
     * broker is needed: the factory does not connect until somebody uses it.
     */
    @Test
    void aConnectionToTheBrokerIsNotWaitedForWithoutADeadline() {
        CachingConnectionFactory factory = context.getBean(CachingConnectionFactory.class);

        assertEquals(5000, factory.getRabbitConnectionFactory().getConnectionTimeout());
    }

}
