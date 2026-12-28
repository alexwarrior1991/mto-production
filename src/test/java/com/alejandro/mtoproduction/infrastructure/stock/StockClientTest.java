package com.alejandro.mtoproduction.infrastructure.stock;

import com.alejandro.mtoproduction.application.exception.StockNotCalledException;
import com.alejandro.mtoproduction.application.exception.StockRejectedException;
import com.alejandro.mtoproduction.application.exception.StockUnavailableException;
import com.alejandro.mtoproduction.application.service.StockClient.StockMaterial;
import com.alejandro.mtoproduction.application.service.StockClient.StockOrigin;
import com.alejandro.mtoproduction.configuration.security.KeycloakHttpProperties;
import com.alejandro.mtoproduction.configuration.stock.StockClientConfiguration;
import com.alejandro.mtoproduction.configuration.stock.StockProperties;
import com.alejandro.mtoproduction.configuration.stock.StockCircuitBreakerExecutorConfiguration;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JAutoConfiguration;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * El contrato con mto-stock, contra un servidor simulado: las rutas y los cuerpos que se mandan, lo que se
 * lee de sus respuestas, y como llega un fallo: un rechazo (un 4xx de negocio, con su codigo) o una caida
 * (todo lo demas), que es lo unico que cuenta para el circuito; y los plazos del cliente tal como lo arma su
 * configuracion (el token, la llamada entera).
 */
class StockClientTest {

    private static final String STOCK = "http://stock:8080";
    private static final UUID MATERIAL = UUID.fromString("11111111-0000-4000-8000-000000000001");
    private static final UUID WAREHOUSE = UUID.fromString("22222222-0000-4000-8000-000000000002");
    private static final UUID PROJECT = UUID.fromString("33333333-0000-4000-8000-000000000003");

    private MockRestServiceServer server;
    private RestClientStockClient client;
    private CircuitBreakerRegistry registry;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(STOCK);
        server = MockRestServiceServer.bindTo(builder).build();
        // El circuito de produccion, tal como lo configura StockClientConfiguration, con umbrales bajos: dos
        // fallos seguidos lo abren.
        registry = CircuitBreakerRegistry.ofDefaults();
        client = new RestClientStockClient(builder.build(), circuitFactory(registry, Duration.ofSeconds(5)).create("stock"));
    }

    private static Resilience4JCircuitBreakerFactory circuitFactory(CircuitBreakerRegistry registry, Duration timeout) {
        Resilience4JCircuitBreakerFactory factory = new Resilience4JCircuitBreakerFactory(registry, TimeLimiterRegistry.ofDefaults(), null);
        new StockClientConfiguration().stockCircuitBreakerCustomizer(properties(STOCK, Duration.ofSeconds(2), timeout)).customize(factory);
        return factory;
    }

    private static StockProperties properties(String stockUrl, Duration readTimeout, Duration circuitTimeout) {
        return new StockProperties(true, stockUrl, "mto-services", Duration.ofSeconds(2), readTimeout,
                new StockProperties.CircuitBreaker(2, 2, 50, Duration.ofSeconds(30), circuitTimeout));
    }

    /** El estado del circuito que creo la primera llamada; pedirlo antes lo crearia con la configuracion por defecto. */
    private CircuitBreaker.State circuit() {
        return registry.find("stock").orElseThrow().getState();
    }

    /** Un material se lee con las claves que se copian en el parte; uno que no existe es vacio, no un fallo. */
    @Test
    void aMaterialIsReadWithWhatAReportCopiesAndAMissingOneIsEmpty() {
        server.expect(requestTo(STOCK + "/api/v1/inventory/materials/" + MATERIAL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"" + MATERIAL + "\",\"code\":\"HA-25\",\"name\":\"Hormigon HA-25\",\"unitOfMeasure\":\"m3\","
                        + "\"active\":true,\"minimumStockLevel\":10,\"somethingNew\":1}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(STOCK + "/api/v1/inventory/materials/" + WAREHOUSE)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON).body("{\"errorCode\":\"MAT-404\"}"));

        assertEquals(Optional.of(new StockMaterial(MATERIAL, "HA-25", "Hormigon HA-25", "m3", true)), client.findMaterialById(MATERIAL));
        assertEquals(Optional.empty(), client.findMaterialById(WAREHOUSE));
        server.verify();
    }

    /** El proyecto de un paquete se busca por su codigo y se elige la coincidencia exacta: EP-6, no EP-60. */
    @Test
    void theProjectOfAPackageIsTheExactMatchOfItsCode() {
        server.expect(requestTo(STOCK + "/api/v1/inventory/projects?search=EP-6&size=200&sort=code,asc")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"content\":[{\"id\":\"" + PROJECT + "\",\"code\":\"EP-6\"},{\"id\":\"" + MATERIAL
                        + "\",\"code\":\"EP-60\"}]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(STOCK + "/api/v1/inventory/projects?search=EP-7&size=200&sort=code,asc")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"content\":[{\"id\":\"" + MATERIAL + "\",\"code\":\"EP-70\"}]}", MediaType.APPLICATION_JSON));

        assertEquals(Optional.of(PROJECT), client.findProjectIdByCode("EP-6"));
        assertEquals(Optional.empty(), client.findProjectIdByCode("EP-7"));
        server.verify();
    }

    /** Una salida lleva su clave de idempotencia y un cuerpo sin hora y sin lo vacio, para que un reintento sea el mismo. */
    @Test
    void anOutputCarriesItsIdempotencyKeyAndABodyThatIsTheSameOnEveryAttempt() {
        server.expect(requestTo(STOCK + "/api/v1/inventory/movements/outputs")).andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "mto-production:material-usage:l1"))
                .andExpect(content().json("{\"materialId\":\"" + MATERIAL + "\",\"warehouseId\":\"" + WAREHOUSE + "\",\"projectId\":\"" + PROJECT
                        + "\",\"quantity\":12.5,\"externalReference\":\"PR-000042\",\"notes\":\"Macizo 1\"}", JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body("{\"id\":\"" + PROJECT + "\"}"));
        server.expect(requestTo(STOCK + "/api/v1/inventory/movements/outputs")).andExpect(method(HttpMethod.POST))
                .andExpect(headerDoesNotExist("Idempotency-Key"))
                .andExpect(content().json("{\"materialId\":\"" + MATERIAL + "\",\"warehouseId\":\"" + WAREHOUSE + "\",\"quantity\":1}",
                        JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED));

        client.output(MATERIAL, WAREHOUSE, PROJECT, new BigDecimal("12.5"), "PR-000042", "Macizo 1", null, "mto-production:material-usage:l1");
        client.output(MATERIAL, WAREHOUSE, null, BigDecimal.ONE, null, null, null, null);
        server.verify();
    }

    /**
     * El origen de una salida es su parte: {@code {type, id, code}} con el tipo PRODUCTION_REPORT. Lo demas del
     * cuerpo (la referencia, que sigue siendo el codigo, las notas) y la clave salen como sin el; sin origen, la
     * clave no viaja.
     */
    @Test
    void anOutputSaysTheDailyReportItComesFromWithItsThreeKeysAndTheRestOfTheBodyAsBefore() {
        UUID report = UUID.randomUUID();
        server.expect(requestTo(STOCK + "/api/v1/inventory/movements/outputs")).andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "mto-production:material-usage:l1"))
                .andExpect(content().json("{\"materialId\":\"" + MATERIAL + "\",\"warehouseId\":\"" + WAREHOUSE + "\",\"projectId\":\"" + PROJECT
                        + "\",\"quantity\":12.5,\"externalReference\":\"PR-000042\",\"notes\":\"Macizo 1\",\"origin\":{\"type\":\"PRODUCTION_REPORT\","
                        + "\"id\":\"" + report + "\",\"code\":\"PR-000042\"}}", JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED));

        client.output(MATERIAL, WAREHOUSE, PROJECT, new BigDecimal("12.5"), "PR-000042", "Macizo 1", StockOrigin.ofReport(report, "PR-000042"),
                "mto-production:material-usage:l1");
        server.verify();

        assertThrows(IllegalArgumentException.class, () -> new StockOrigin(null, "PR-000042"), "Never half an origin: mto-stock answers 400");
        assertThrows(IllegalArgumentException.class, () -> new StockOrigin(report, " "));
    }

    /** Sin existencias es un rechazo, con el codigo y el motivo de stock; un 5xx o la cuenta de servicio rechazada, una caida. */
    @Test
    void aBusinessRefusalIsARejectionWithItsCodeAndEverythingElseIsAnOutage() {
        String outputs = STOCK + "/api/v1/inventory/movements/outputs";
        server.expect(requestTo(outputs)).andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                .body("{\"status\":409,\"errorCode\":\"STK-001\",\"message\":\"Not enough stock: available 2, requested 10\"}"));
        server.expect(requestTo(outputs)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(outputs)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        StockRejectedException rejected = assertThrows(StockRejectedException.class,
                () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
        assertEquals("STK-001", rejected.getStockErrorCode());
        assertEquals(409, rejected.getStatus());
        assertEquals("Not enough stock: available 2, requested 10", rejected.getMessage());
        assertThrows(StockUnavailableException.class, () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
        StockUnavailableException account = assertThrows(StockUnavailableException.class,
                () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
        assertTrue(account.getMessage().contains("403"), account.getMessage());
        server.verify();
    }

    /** Tres rechazos seguidos con un circuito que abre con dos fallos: sigue cerrado, porque stock respondio. */
    @Test
    void aRejectionDoesNotCountForTheCircuit() {
        String outputs = STOCK + "/api/v1/inventory/movements/outputs";
        for (int times = 0; times < 3; times++) {
            server.expect(requestTo(outputs)).andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":409,\"errorCode\":\"STK-001\",\"message\":\"Not enough stock\"}"));
        }
        server.expect(requestTo(outputs)).andRespond(withStatus(HttpStatus.CREATED));

        for (int times = 0; times < 3; times++) {
            assertThrows(StockRejectedException.class, () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
        }

        assertEquals(CircuitBreaker.State.CLOSED, circuit());
        client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k");
        server.verify();
    }

    /** Con el almacen caido el circuito abre, y la llamada siguiente falla al instante sin salir: es una caida mas. */
    @Test
    void anOpenCircuitFailsFastWithoutCallingStock() {
        String outputs = STOCK + "/api/v1/inventory/movements/outputs";
        server.expect(requestTo(outputs)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(outputs)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThrows(StockUnavailableException.class, () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
        // 403 habla de la cuenta de servicio, no de la salida: es una caida y cuenta.
        assertThrows(StockUnavailableException.class, () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
        assertEquals(CircuitBreaker.State.OPEN, circuit());

        // Tercera llamada: el servidor simulado no espera nada mas, asi que si llegara fallaria el test.
        StockUnavailableException fastFailure = assertThrows(StockUnavailableException.class,
                () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
        // Y lo dice: lo pedido seguro que no viajo, asi que la linea no queda en duda.
        assertInstanceOf(StockNotCalledException.class, fastFailure, fastFailure.getMessage());
        server.verify();
    }

    /**
     * Con los hilos virtuales activos, la llamada a stock corre en un hilo virtual del circuito
     * ({@code stock-circuit-N}); sin ellos, en el pool de plataforma que trae Spring Cloud CircuitBreaker. Con la
     * autoconfiguracion real de Resilience4j, que es la que aplica los customizers a la fabrica.
     */
    @Test
    void theStockCallRunsOnAVirtualThreadOnlyWithVirtualThreadsOn() {
        Thread withVirtualThreads = threadOfAStockCall(true);
        assertTrue(withVirtualThreads.isVirtual(), withVirtualThreads.getName());
        assertTrue(withVirtualThreads.getName().startsWith("stock-circuit-"), withVirtualThreads.getName());

        assertFalse(threadOfAStockCall(false).isVirtual());
    }

    private static Thread threadOfAStockCall(boolean virtualThreads) {
        Thread[] thread = new Thread[1];
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Resilience4JAutoConfiguration.class))
                .withUserConfiguration(StockCircuitBreakerExecutorConfiguration.class)
                .withBean(CircuitBreakerRegistry.class, CircuitBreakerRegistry::ofDefaults)
                .withBean(TimeLimiterRegistry.class, TimeLimiterRegistry::ofDefaults)
                .withPropertyValues("spring.threads.virtual.enabled=" + virtualThreads, "app.stock.enabled=true")
                .run(context -> thread[0] = context.getBean(CircuitBreakerFactory.class).create("stock").run(Thread::currentThread));
        return thread[0];
    }

    /**
     * Un almacen que contesta a cuentagotas (las cabeceras, y luego un byte cada poco): el plazo de
     * {@code app.stock.read-timeout} es de la respuesta ENTERA, no de cada lectura del socket. Con
     * {@code SimpleClientHttpRequestFactory} cada byte renovaba el plazo y la llamada no se cortaba nunca.
     */
    @Test
    void aStockThatAnswersByDripsIsCutByTheTotalTimeoutOfTheCall() throws Exception {
        try (ServerSocket drip = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            Thread server = Thread.ofVirtual().start(() -> {
                while (!drip.isClosed()) {
                    try (Socket socket = drip.accept()) {
                        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n"
                                + "Content-Length: 100000\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                        socket.getOutputStream().flush();
                        while (true) {
                            socket.getOutputStream().write(' ');
                            socket.getOutputStream().flush();
                            Thread.sleep(50);
                        }
                    } catch (Exception closed) {
                        // El cliente corto, o el test termino.
                    }
                }
            });
            StockClientConfiguration configuration = new StockClientConfiguration();
            DefaultListableBeanFactory none = new DefaultListableBeanFactory();
            RestClient restClient = configuration.stockRestClient(RestClient.builder(),
                    properties("http://127.0.0.1:" + drip.getLocalPort(), Duration.ofMillis(400), Duration.ofSeconds(30)),
                    new KeycloakHttpProperties(Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofSeconds(1)),
                    none.getBeanProvider(ClientRegistrationRepository.class), none.getBeanProvider(OAuth2AuthorizedClientService.class));
            RestClientStockClient dripping = new RestClientStockClient(restClient,
                    circuitFactory(CircuitBreakerRegistry.ofDefaults(), Duration.ofSeconds(30)).create("stock"));

            assertTimeoutPreemptively(Duration.ofSeconds(5),
                    () -> assertThrows(StockUnavailableException.class, () -> dripping.findMaterialById(MATERIAL)),
                    "The timeout of a call is renewed by every byte");
            server.interrupt();
        }
    }

    /**
     * Un Keycloak que acepta la conexion y no contesta al pedirle el token: el cliente de token por defecto de
     * Spring Security no tiene plazo y dejaba colgado a quien enviaba un parte. Con el plazo de
     * {@code app.keycloak.http.token-read-timeout} es una caida del almacen: la linea queda FAILED y se reintenta.
     */
    @Test
    void aKeycloakThatAcceptsTheTokenRequestAndNeverAnswersIsStockUnavailableWithinTheTimeout() throws Exception {
        try (ServerSocket mute = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            String keycloak = "http://127.0.0.1:" + mute.getLocalPort();
            RestClientStockClient wired = wiredClient(keycloak, keycloak + "/realms/mto/protocol/openid-connect/token");

            StockUnavailableException down = assertTimeoutPreemptively(Duration.ofSeconds(5),
                    () -> assertThrows(StockUnavailableException.class, () -> wired.findMaterialById(MATERIAL)),
                    "The token request has no timeout");

            assertInstanceOf(OAuth2AuthorizationException.class, down.getCause(), "It is the token request that timed out");
        }
    }

    /**
     * El cliente de token con plazo sigue siendo el de OAuth2: manda el formulario de client_credentials con el
     * secreto en Basic, lee la respuesta de token (el Bearer sale hacia mto-stock), y convierte un 400 de OAuth2
     * en su error, que aqui es una caida del almacen y no un rechazo.
     */
    @Test
    void theTokenClientWithTimeoutsStillSpeaksOAuth2AndTheTokenTravelsAsBearer() throws Exception {
        List<String> tokenRequests = new CopyOnWriteArrayList<>();
        List<String> bearers = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/realms/mto/protocol/openid-connect/token", exchange -> {
            tokenRequests.add(exchange.getRequestHeaders().getFirst("Content-Type") + "|" + exchange.getRequestHeaders().getFirst("Authorization")
                    + "|" + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, "{\"access_token\":\"the-token\",\"token_type\":\"Bearer\",\"expires_in\":300}");
        });
        server.createContext("/realms/disabled/token", exchange -> respond(exchange, 400,
                "{\"error\":\"unauthorized_client\",\"error_description\":\"Client not enabled to retrieve service account\"}"));
        server.createContext("/api/v1/inventory/materials/", exchange -> {
            bearers.add(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 200, "{\"id\":\"" + MATERIAL + "\",\"code\":\"HA-25\",\"name\":\"Hormigon HA-25\",\"unitOfMeasure\":\"m3\",\"active\":true}");
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();

            Optional<StockMaterial> material = wiredClient(base, base + "/realms/mto/protocol/openid-connect/token").findMaterialById(MATERIAL);

            assertEquals("HA-25", material.orElseThrow().code());
            assertEquals(List.of("Bearer the-token"), bearers);
            assertEquals(1, tokenRequests.size());
            assertTrue(tokenRequests.getFirst().startsWith("application/x-www-form-urlencoded"), tokenRequests.getFirst());
            assertTrue(tokenRequests.getFirst().contains("|Basic "), tokenRequests.getFirst());
            assertTrue(tokenRequests.getFirst().endsWith("grant_type=client_credentials"), tokenRequests.getFirst());

            // Un 400 con el error de OAuth2 lo lee OAuth2ErrorResponseErrorHandler: llega su codigo.
            StockUnavailableException disabled = assertThrows(StockUnavailableException.class,
                    () -> wiredClient(base, base + "/realms/disabled/token").findMaterialById(MATERIAL));
            assertEquals("unauthorized_client", assertInstanceOf(OAuth2AuthorizationException.class, disabled.getCause()).getError()
                    .getErrorCode(), "The OAuth2 error handler is still there");
        } finally {
            server.stop(0);
        }
    }

    /**
     * Lo que seguro no salio de este proceso no deja la linea en duda: sin token (Keycloak dice que no) y sin
     * conexion con mto-stock (rechazada) son {@code StockNotCalledException}. Para el circuito siguen siendo una
     * caida: dos seguidas lo abren. Un 503, que si viajo, sigue siendo una caida a secas.
     */
    @Test
    void aFailedTokenOrARefusedConnectionNeverLeftAndStillCountsForTheCircuit() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/realms/mto/protocol/openid-connect/token",
                exchange -> respond(exchange, 200, "{\"access_token\":\"the-token\",\"token_type\":\"Bearer\",\"expires_in\":300}"));
        server.createContext("/realms/disabled/token", exchange -> respond(exchange, 400,
                "{\"error\":\"unauthorized_client\",\"error_description\":\"Client not enabled to retrieve service account\"}"));
        server.createContext("/api/v1/inventory/movements/outputs", exchange -> respond(exchange, 503, "{}"));
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            String token = base + "/realms/mto/protocol/openid-connect/token";
            int closedPort;
            try (ServerSocket closed = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                closedPort = closed.getLocalPort();
            }

            CircuitBreakerRegistry withoutToken = CircuitBreakerRegistry.ofDefaults();
            RestClientStockClient noToken = wiredClient(base, base + "/realms/disabled/token", withoutToken);
            for (int times = 0; times < 2; times++) {
                StockNotCalledException notCalled = assertThrows(StockNotCalledException.class,
                        () -> noToken.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
                assertInstanceOf(OAuth2AuthorizationException.class, notCalled.getCause());
            }
            assertEquals(CircuitBreaker.State.OPEN, withoutToken.find("stock").orElseThrow().getState(), "No token is an outage for the circuit");

            CircuitBreakerRegistry withoutConnection = CircuitBreakerRegistry.ofDefaults();
            RestClientStockClient refused = wiredClient("http://127.0.0.1:" + closedPort, token, withoutConnection);
            for (int times = 0; times < 2; times++) {
                assertThrows(StockNotCalledException.class, () -> refused.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
            }
            assertEquals(CircuitBreaker.State.OPEN, withoutConnection.find("stock").orElseThrow().getState(),
                    "A refused connection is an outage for the circuit");

            // Un 503 llego a mto-stock: pudo viajar, asi que no es "no se llamo".
            StockUnavailableException answered = assertThrows(StockUnavailableException.class,
                    () -> wiredClient(base, token).output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, null, "k"));
            assertFalse(answered instanceof StockNotCalledException, answered.getMessage());
        } finally {
            server.stop(0);
        }
    }

    private static RestClientStockClient wiredClient(String stockUrl, String tokenUri) {
        return wiredClient(stockUrl, tokenUri, CircuitBreakerRegistry.ofDefaults());
    }

    /** El cliente como lo arma la configuracion real, con su gestor de tokens, contra ese servidor y con plazos de test. */
    private static RestClientStockClient wiredClient(String stockUrl, String tokenUri, CircuitBreakerRegistry registry) {
        ClientRegistration registration = ClientRegistration.withRegistrationId("mto-services")
                .clientId("mto-production-svc")
                .clientSecret("not-a-secret")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri(tokenUri)
                .build();
        ClientRegistrationRepository registrations = new InMemoryClientRegistrationRepository(registration);
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("registrations", registrations);
        beans.registerSingleton("authorizedClients", new InMemoryOAuth2AuthorizedClientService(registrations));
        Duration timeout = Duration.ofMillis(300);
        StockClientConfiguration configuration = new StockClientConfiguration();
        return configuration.stockClient(configuration.stockRestClient(RestClient.builder(),
                properties(stockUrl, Duration.ofSeconds(2), Duration.ofSeconds(30)),
                new KeycloakHttpProperties(timeout, timeout, timeout, timeout),
                beans.getBeanProvider(ClientRegistrationRepository.class), beans.getBeanProvider(OAuth2AuthorizedClientService.class)),
                circuitFactory(registry, Duration.ofSeconds(30)));
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String json) throws java.io.IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        try (exchange) {
            exchange.getResponseBody().write(body);
        }
    }
}
