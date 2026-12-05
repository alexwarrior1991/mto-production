package com.alejandro.mtoproduction.infrastructure.stock;

import com.alejandro.mtoproduction.application.exception.StockRejectedException;
import com.alejandro.mtoproduction.application.exception.StockUnavailableException;
import com.alejandro.mtoproduction.application.service.StockClient.StockMaterial;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
 * (todo lo demas).
 */
class StockClientTest {

    private static final String STOCK = "http://stock:8080";
    private static final UUID MATERIAL = UUID.fromString("11111111-0000-4000-8000-000000000001");
    private static final UUID WAREHOUSE = UUID.fromString("22222222-0000-4000-8000-000000000002");
    private static final UUID PROJECT = UUID.fromString("33333333-0000-4000-8000-000000000003");

    private MockRestServiceServer server;
    private RestClientStockClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(STOCK);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new RestClientStockClient(builder.build());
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

        client.output(MATERIAL, WAREHOUSE, PROJECT, new BigDecimal("12.5"), "PR-000042", "Macizo 1", "mto-production:material-usage:l1");
        client.output(MATERIAL, WAREHOUSE, null, BigDecimal.ONE, null, null, null);
        server.verify();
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
                () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, "k"));
        assertEquals("STK-001", rejected.getStockErrorCode());
        assertEquals(409, rejected.getStatus());
        assertEquals("Not enough stock: available 2, requested 10", rejected.getMessage());
        assertThrows(StockUnavailableException.class, () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, "k"));
        StockUnavailableException account = assertThrows(StockUnavailableException.class,
                () -> client.output(MATERIAL, WAREHOUSE, null, BigDecimal.TEN, null, null, "k"));
        assertTrue(account.getMessage().contains("403"), account.getMessage());
        server.verify();
    }
}
