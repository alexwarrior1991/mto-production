package com.alejandro.mtoproduction.configuration.stock;

import com.alejandro.mtoproduction.configuration.security.KeycloakHttpClients;
import com.alejandro.mtoproduction.configuration.security.KeycloakHttpProperties;
import com.alejandro.mtoproduction.infrastructure.stock.RestClientStockClient;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.client.RestClient;

/**
 * El cliente HTTP hacia mto-stock, activo con {@code app.stock.enabled=true} (el valor por defecto), como el
 * de mto-maintenance y con su mismo circuito ({@code stock}): un fallo deja la linea {@code FAILED}, y con el
 * almacen caido las llamadas fallan al instante en vez de gastar su plazo cada una.
 *
 * <p>Cada llamada tiene un plazo TOTAL ({@code app.stock.read-timeout}): la fabrica de peticiones es la del
 * {@code HttpClient} de la JDK que construye Boot, cuyo plazo de lectura cubre la respuesta entera. Con
 * {@code SimpleClientHttpRequestFactory} el plazo era de cada lectura del socket, y un almacen que contestaba
 * a cuentagotas no se cortaba nunca.</p>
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
    static final String STOCK_CIRCUIT_BREAKER = "stock";

    @Bean
    public RestClient stockRestClient(RestClient.Builder builder, StockProperties properties, KeycloakHttpProperties httpProperties,
                                      ObjectProvider<ClientRegistrationRepository> clientRegistrations,
                                      ObjectProvider<OAuth2AuthorizedClientService> authorizedClients) {
        RestClient.Builder stockBuilder = builder.clone().baseUrl(properties.baseUrl())
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(HttpClientSettings.defaults()
                        .withTimeouts(properties.connectTimeout(), properties.readTimeout())));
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

    /**
     * Umbrales del circuito 'stock'. Spring Cloud CircuitBreaker no lee las propiedades resilience4j.* del
     * starter de Boot (no esta en el classpath), asi que se configura aqui con los valores de
     * app.stock.circuit-breaker, como en mto-maintenance.
     *
     * <p>Un rechazo de stock (un 4xx de negocio, {@link RestClientStockClient#isRejection}) no cuenta ni como
     * fallo ni como exito: stock ha respondido, asi que no dice nada de si esta caido.</p>
     */
    @Bean
    public Customizer<Resilience4JCircuitBreakerFactory> stockCircuitBreakerCustomizer(StockProperties properties) {
        StockProperties.CircuitBreaker settings = properties.circuitBreaker();
        return factory -> factory.configure(builder -> builder
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                        .slidingWindowSize(settings.slidingWindowSize())
                        .minimumNumberOfCalls(settings.minimumNumberOfCalls())
                        .failureRateThreshold(settings.failureRateThreshold())
                        .waitDurationInOpenState(settings.waitDurationInOpenState())
                        .automaticTransitionFromOpenToHalfOpenEnabled(true)
                        .ignoreException(RestClientStockClient::isRejection)
                        .build())
                .timeLimiterConfig(TimeLimiterConfig.custom()
                        .timeoutDuration(settings.timeout())
                        .build()), STOCK_CIRCUIT_BREAKER);
    }

    @Bean
    public RestClientStockClient stockClient(RestClient stockRestClient, CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        return new RestClientStockClient(stockRestClient, circuitBreakerFactory.create(STOCK_CIRCUIT_BREAKER));
    }
}
