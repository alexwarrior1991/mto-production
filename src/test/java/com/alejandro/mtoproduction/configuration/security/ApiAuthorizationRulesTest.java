package com.alejandro.mtoproduction.configuration.security;

import com.alejandro.mtoproduction.infrastructure.web.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Que cada recurso pida su permiso y que ninguno implique a otro: leer no escribe, escribir un parte no lo
 * aprueba, y supervisar sin escribir tampoco. Contra controladores sonda en las rutas reales: lo que se
 * prueba son los patrones de la cadena, no los servicios.
 */
@WebMvcTest(controllers = ApiAuthorizationRulesTest.Probes.class)
@AutoConfigureMockMvc
@Import({SecurityConfiguration.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, GlobalExceptionHandler.class,
        ApiAuthorizationRulesTest.Probes.class})
@TestPropertySource(properties = {
        "app.security.client-id=mto-production-api",
        "app.security.principal-claim=preferred_username",
        "app.security.audience-validation-enabled=false",
        "app.security.expose-api-docs=false",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:8082/realms/mto"
})
class ApiAuthorizationRulesTest {

    private static final String API = SecurityConfiguration.API;

    private static final String READ = SecurityRoles.PRODUCTION_READ;
    private static final String WRITE = SecurityRoles.PRODUCTION_WRITE;
    private static final String SUPERVISE = SecurityRoles.PRODUCTION_SUPERVISE;
    private static final String DELETE = SecurityRoles.PRODUCTION_DELETE;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void withoutATokenEverythingUnderTheApiIsUnauthorized() throws Exception {
        mockMvc.perform(get(API + "/progress")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.errorCode").value("AUTH-401"));
        mockMvc.perform(post(API + "/daily-reports")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/outbox")).andExpect(status().isUnauthorized());
    }

    @Test
    void readingNeedsProductionReadAndNothingElseImpliesIt() throws Exception {
        for (String path : new String[]{"/progress", "/progress/tracks", "/progress/teams", "/progress/dashboard", "/tracks/52/progress", "/daily-reports",
                "/daily-reports/1/revisions", "/wire-runs", "/wire-runs/proposals", "/activities", "/activities/EARTHING/revisions", "/targets",
                "/elements", "/teams", "/vehicles", "/progress/markings", "/progress/markings/status"}) {
            expect(get(API + path), 200, READ);
        }
        expect(get(API + "/progress"), 403, WRITE, SUPERVISE, DELETE);
        expect(get(API + "/daily-reports"), 403, WRITE, SUPERVISE, DELETE);
    }

    @Test
    void theDailyReportsAndTheirLinesAreProductionWrite() throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{post(API + "/daily-reports"),
                patch(API + "/daily-reports/1"), post(API + "/daily-reports/1/entries"), put(API + "/daily-reports/1/people"),
                put(API + "/daily-reports/1/vehicles"),
                post(API + "/daily-reports/1/materials"), post(API + "/daily-reports/1/materials/2/sync"),
                post(API + "/daily-reports/1/submit")}) {
            expect(request, 200, WRITE);
        }
        expect(post(API + "/daily-reports"), 403, READ, SUPERVISE, DELETE);
        expect(post(API + "/daily-reports/1/entries"), 403, READ, SUPERVISE);
        expect(put(API + "/daily-reports/1/vehicles"), 403, READ, SUPERVISE, DELETE);
    }

    /** Aprobar y rechazar piden los dos permisos: ni escribir solo, ni supervisar solo. */
    @Test
    void approvingAndRejectingAReportNeedSuperviseTogetherWithWrite() throws Exception {
        for (String transition : new String[]{"/approve", "/reject"}) {
            expect(post(API + "/daily-reports/1" + transition), 200, SUPERVISE, WRITE);
            expect(post(API + "/daily-reports/1" + transition), 403, WRITE);
            expect(post(API + "/daily-reports/1" + transition), 403, SUPERVISE);
            expect(post(API + "/daily-reports/1" + transition), 403, READ, DELETE);
        }
    }

    @Test
    void wireRunsActivitiesAndTargetsAreOfWhoeverSupervises() throws Exception {
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{post(API + "/wire-runs"),
                patch(API + "/wire-runs/1"), patch(API + "/activities/FOUNDATION_CONCRETE"),
                put(API + "/targets/5/FOUNDATION_CONCRETE")}) {
            expect(request, 200, SUPERVISE, WRITE);
        }
        expect(post(API + "/wire-runs"), 403, WRITE);
        expect(post(API + "/wire-runs"), 403, SUPERVISE);
        expect(patch(API + "/activities/FOUNDATION_CONCRETE"), 403, WRITE);
        expect(put(API + "/targets/5/FOUNDATION_CONCRETE"), 403, WRITE, READ, DELETE);
    }

    /** Poner avance a mano es de quien aprueba los partes: no hay nadie detras que lo revise. Deshacerlo, igual, sin pedir borrar. */
    @Test
    void markingProgressByHandNeedsSuperviseTogetherWithWrite() throws Exception {
        for (String route : new String[]{"/progress/markings", "/progress/markings/clear", "/progress/markings/1/undo", "/wire-runs/proposals"}) {
            expect(post(API + route), 200, SUPERVISE, WRITE);
            expect(post(API + route), 403, WRITE);
            expect(post(API + route), 403, SUPERVISE);
            expect(post(API + route), 403, READ, DELETE);
        }
    }

    /** Lo que llega de otros servicios se lee, y nadie lo escribe por la API. */
    @Test
    void elementsTeamsAndVehiclesAreWrittenByNobody() throws Exception {
        for (String role : new String[]{READ, WRITE, SUPERVISE, DELETE}) {
            expect(post(API + "/elements"), 403, role);
            expect(post(API + "/teams"), 403, role);
            expect(post(API + "/vehicles"), 403, role);
        }
        expect(post(API + "/elements"), 403, SUPERVISE, WRITE);
    }

    @Test
    void deletingSomethingWholeIsProductionDeleteAndWritingDoesNotImplyIt() throws Exception {
        expect(delete(API + "/daily-reports/1"), 200, DELETE);
        expect(delete(API + "/wire-runs/1"), 200, DELETE);
        expect(delete(API + "/targets/5/FOUNDATION_CONCRETE"), 200, DELETE);
        expect(delete(API + "/daily-reports/1"), 403, WRITE, SUPERVISE, READ);
        expect(delete(API + "/targets/5/FOUNDATION_CONCRETE"), 403, WRITE, SUPERVISE);
    }

    /** Quitar una linea de un parte es corregir lo que se acaba de registrar: es de quien escribe, no de quien borra. */
    @Test
    void removingALineOfAReportIsProductionWrite() throws Exception {
        expect(delete(API + "/daily-reports/1/entries/2"), 200, WRITE);
        expect(delete(API + "/daily-reports/1/materials/2"), 200, WRITE);
        expect(delete(API + "/daily-reports/1/entries/2"), 403, DELETE);
        expect(delete(API + "/daily-reports/1/entries/2"), 403, READ, SUPERVISE);
    }

    @Test
    void aRouteNobodyDeclaredIsDenied() throws Exception {
        expect(post(API + "/undeclared"), 403, WRITE, SUPERVISE, DELETE, READ);
    }

    @Test
    void writingThroughActuatorIsOpsWriteAndReadingItOpsMetrics() throws Exception {
        expect(post("/actuator/outbox"), 403, SecurityRoles.OPS_METRICS, WRITE);
        expect(get("/actuator/outbox"), 403, READ);
    }

    private void expect(MockHttpServletRequestBuilder request, int status, String... roles) throws Exception {
        mockMvc.perform(request.with(withRoles(roles))).andExpect(status().is(status));
    }

    private static JwtRequestPostProcessor withRoles(String... roles) {
        String[] authorities = new String[roles.length];
        for (int index = 0; index < roles.length; index++) {
            authorities[index] = SecurityAuthorityPrefixes.ROLE_PREFIX + roles[index];
        }
        return jwt().authorities(AuthorityUtils.createAuthorityList(authorities));
    }

    /**
     * El pool no da una conexion dentro de {@code spring.datasource.hikari.connection-timeout} (10 s, por
     * debajo de los 15 s del gateway): Spring lo dice con {@code CannotCreateTransactionException}, y es un
     * 503 {@code APP-503} con {@code Retry-After}, no el 500 {@code APP-500} del cajon de sastre.
     */
    @Test
    void aRequestThatGetsNoDatabaseConnectionInTimeIs503WithRetryAfterAndNotA500() throws Exception {
        mockMvc.perform(get(API + "/no-connection").with(withRoles(READ)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "1"))
                .andExpect(jsonPath("$.errorCode").value("APP-503"));
    }

    @RestController
    @RequestMapping(SecurityConfiguration.API)
    static class Probes {

        /** Lo que lanza Spring cuando Hikari no da una conexion a tiempo. */
        @GetMapping("/no-connection")
        String noConnection() {
            throw new CannotCreateTransactionException("Could not open JPA EntityManager for transaction",
                    new java.sql.SQLTransientConnectionException("HikariPool-1 - Connection is not available, request timed out after 10000ms"));
        }

        @GetMapping({"/progress", "/progress/tracks", "/progress/teams", "/progress/dashboard", "/tracks/{id}/progress", "/daily-reports",
                "/daily-reports/{id}/revisions", "/wire-runs", "/wire-runs/proposals", "/activities", "/activities/{id}/revisions",
                "/targets", "/elements", "/teams", "/vehicles", "/progress/markings", "/progress/markings/status"})
        String read() {
            return "ok";
        }

        @PostMapping({"/daily-reports", "/daily-reports/{id}/entries", "/daily-reports/{id}/materials", "/daily-reports/{id}/materials/{line}/sync", "/daily-reports/{id}/submit",
                "/daily-reports/{id}/approve", "/daily-reports/{id}/reject", "/wire-runs", "/elements", "/teams", "/vehicles",
                "/progress/markings", "/progress/markings/clear", "/progress/markings/{id}/undo", "/wire-runs/proposals", "/undeclared"})
        String create() {
            return "ok";
        }

        @PatchMapping({"/daily-reports/{id}", "/wire-runs/{id}", "/activities/{id}"})
        String patchIt(@PathVariable String id) {
            return "ok";
        }

        @PutMapping({"/daily-reports/{id}/people", "/daily-reports/{id}/vehicles", "/targets/{id}/{activity}"})
        String replace(@PathVariable String id) {
            return "ok";
        }

        @DeleteMapping({"/daily-reports/{id}", "/daily-reports/{id}/entries/{entry}", "/daily-reports/{id}/materials/{line}",
                "/wire-runs/{id}", "/targets/{id}/{activity}"})
        String remove(@PathVariable String id) {
            return "ok";
        }
    }
}
