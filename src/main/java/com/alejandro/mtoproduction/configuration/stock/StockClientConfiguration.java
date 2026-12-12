package com.alejandro.mtoproduction.configuration.stock;

import com.alejandro.mtoproduction.configuration.security.KeycloakHttpClients;
import com.alejandro.mtoproduction.configuration.security.KeycloakHttpProperties;
import com.alejandro.mtoproduction.infrastructure.stock.RestClientStockClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/**
 * El cliente HTTP hacia mto-stock, activo con {@code app.stock.enabled=true} (el valor por defecto), como el
 * de mto-maintenance pero sin circuito: aqui el almacen solo se llama al enviar un parte o al sincronizar una
 * linea, con sus tiempos de espera, y un fallo deja la linea {@code FAILED}.
 *
 * <p>La autenticacion es la cuenta de servicio {@code mto-production-svc} (client_credentials): el token
 * representa a este servicio, no a una persona. El gestor de clientes se construye aqui y no se pide al
 * contexto: el que registra Spring Security por defecto esta ligado a la peticion HTTP. Su peticion de token
 * lleva plazo ({@link KeycloakHttpClients#clientCredentialsProvider}): la de por defecto no tiene ninguno, y un
 * Keycloak que acepta la conexion y no contesta dejaba colgado a quien enviaba un parte. Vencido, es un
 * {@code OAuth2AuthorizationException}, que el cliente da como almacen no disponible.</p>
 */
@Configuration
@EnableConfigurationProperties({StockProperties.class, KeycloakHttpProperties.class})
@ConditionalOnProperty(prefix = "app.stock", name = "enabled", havingValue = "true", matchIfMissing = true)
public class StockClientConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(StockClientConfiguration.class);
    /** Principal nominal de la cuenta de servicio: solo identifica la autorizacion en el servicio de clientes. */
    static final String SERVICE_PRINCIPAL = "mto-production";

    @Bean
    public RestClient stockRestClient(RestClient.Builder builder, StockProperties properties, KeycloakHttpProperties httpProperties,
                                      ObjectProvider<ClientRegistrationRepository> clientRegistrations,
                                      ObjectProvider<OAuth2AuthorizedClientService> authorizedClients) {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(properties.connectTimeout());
        requests.setReadTimeout(properties.readTimeout());
        RestClient.Builder stockBuilder = builder.clone().baseUrl(properties.baseUrl()).requestFactory(requests);
        ClientRegistrationRepository registrations = clientRegistrations.getIfAvailable();
        OAuth2AuthorizedClientService clients = authorizedClients.getIfAvailable();
        OAuth2AuthorizedClientManager manager = registrations == null || clients == null ? null
                : authorizedClientManager(registrations, clients, httpProperties);
        if (manager == null) {
            LOGGER.warn("No OAuth2 client registration is configured: calls to mto-stock will go out without a bearer token");
        } else {
            stockBuilder.requestInterceptor((request, body, execution) -> {
                OAuth2AuthorizedClient client = manager.authorize(OAuth2AuthorizeRequest
                        .withClientRegistrationId(properties.clientRegistrationId())
                        .principal(SERVICE_PRINCIPAL)
                        .build());
                if (client != null) {
                    request.getHeaders().setBearerAuth(client.getAccessToken().getTokenValue());
                }
                return execution.execute(request, body);
            });
        }
        return stockBuilder.build();
    }

    private static OAuth2AuthorizedClientManager authorizedClientManager(ClientRegistrationRepository registrations,
                                                                         OAuth2AuthorizedClientService clients,
                                                                         KeycloakHttpProperties httpProperties) {
        AuthorizedClientServiceOAuth2AuthorizedClientManager manager =
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
        manager.setAuthorizedClientProvider(KeycloakHttpClients.clientCredentialsProvider(httpProperties));
        return manager;
    }

    @Bean
    public RestClientStockClient stockClient(RestClient stockRestClient) {
        return new RestClientStockClient(stockRestClient);
    }
}
