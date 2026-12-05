package com.alejandro.mtoproduction.configuration;

import com.alejandro.mtoproduction.application.dto.error.ApiErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/**
 * Metadatos, esquema de seguridad, etiquetas y respuestas de error reutilizables del OpenAPI.
 *
 * <p>A diferencia de {@code mto-stock}, las rutas no se declaran aqui a mano: springdoc las lee de
 * las anotaciones de los controladores, que son la unica fuente de verdad de la API. Lo que si se
 * fija aqui es lo transversal, que ningun controlador deberia repetir.</p>
 */
@Configuration
public class OpenApiDocumentationConfiguration {

    private static final String JSON = "application/json";
    static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI mtoProductionOpenApi() {
        return new OpenAPI()
                .info(apiInfo())
                // Requisito global: cada operacion documentada pide el bearer salvo que lo anule
                // explicitamente, de modo que anadir un endpoint nuevo no lo publica como abierto.
                .security(List.of(new SecurityRequirement().addList(BEARER_AUTH)))
                .servers(List.of(
                        new Server().url("http://localhost:8091").description("Local development server"),
                        new Server().url("http://localhost:8090/api/production").description("Through mto-gateway")
                ))
                .tags(tags())
                .components(components());
    }

    private static Info apiInfo() {
        return new Info()
                .title("Construction Progress API")
                .description("Construction progress control of the catenary works: the daily report of each "
                        + "construction team (what was built, where, by whom), the progress per activity, track "
                        + "and execution package against what was planned, the wire runs and the catalogue of "
                        + "activities. What there is to build comes from mto-configuration; who builds it, from "
                        + "mto-resources.")
                .version("v1")
                .contact(new Contact()
                        .name("MTO Platform Team")
                        .email("support@example.com"))
                .license(new License()
                        .name("Proprietary"));
    }

    private static List<Tag> tags() {
        return List.of(
                tag("Progress", "How the works advance: per activity, per track and per team, against the planned dates."),
                tag("Daily Reports", "What a construction team did on a date and a shift: its people, its progress lines and its materials."),
                tag("Wire Runs", "Tension lengths: the stretch of wire between two anchorages, the unit stringing, droppers and adjustment are measured on."),
                tag("Activities", "The catalogue of construction activities, in their usual order, with their weight in the total."),
                tag("Targets", "Planned start and end of each activity in an execution package."),
                tag("Elements", "What there is to build, as it arrived from mto-configuration: profiles, cantilevers, disconnectors and section insulators."),
                tag("Teams", "The construction teams, as they arrived from mto-resources.")
        );
    }

    private static Components components() {
        Components components = new Components()
                .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Keycloak-issued JWT access token. Send it as \"Authorization: Bearer <token>\"."))
                .addResponses("BadRequest", errorResponse("Invalid request, validation failure or malformed JSON.", HttpStatus.BAD_REQUEST))
                .addResponses("Unauthorized", errorResponse("Missing, expired or otherwise invalid bearer token.", HttpStatus.UNAUTHORIZED))
                .addResponses("Forbidden", errorResponse("The authenticated user lacks the role required by this operation.", HttpStatus.FORBIDDEN))
                .addResponses("NotFound", errorResponse("The requested resource or business aggregate was not found.", HttpStatus.NOT_FOUND))
                .addResponses("Conflict", errorResponse("The request conflicts with current state: duplicate code, stale version, a rule of a report or of the progress.", HttpStatus.CONFLICT))
                .addResponses("UnprocessableContent", errorResponse("The request is syntactically valid but violates a domain rule.", HttpStatus.UNPROCESSABLE_CONTENT))
                .addResponses("InternalServerError", errorResponse("Unexpected server error. Internal details are not exposed to clients.", HttpStatus.INTERNAL_SERVER_ERROR));
        Map<String, Schema> schemas = ModelConverters.getInstance().readAll(ApiErrorResponse.class);
        schemas.forEach(components::addSchemas);
        return components;
    }

    private static Tag tag(String name, String description) {
        return new Tag().name(name).description(description);
    }

    private static ApiResponse errorResponse(String description, HttpStatus status) {
        return new ApiResponse()
                .description(status.value() + " - " + description)
                .content(new Content().addMediaType(JSON, new MediaType()
                        .schema(new Schema<>().$ref("#/components/schemas/ApiErrorResponse"))));
    }
}
