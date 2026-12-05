package com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq;

/**
 * Lo que este servicio escucha de {@code mto-resources}: su exchange y su clave, que son contrato del
 * emisor, y la cola con su descarte, que son de este servicio porque una cola es de quien la consume.
 *
 * <p>Solo los equipos ({@code mto.resources.team.*}): de ellos sale quien firma un parte y quien
 * trabajo ese dia. Se guardan los de construccion; los de mantenimiento se ignoran en el manejador,
 * el espejo de lo que hace {@code mto-maintenance}.</p>
 */
public final class ResourcesSourceRabbitMqNames {

    /** Exchange de los eventos propios de {@code mto-resources}. */
    public static final String RESOURCES_EXCHANGE = "mto.resources.exchange";

    /** Solo los equipos: {@code created}, {@code updated} y {@code deactivated}. */
    public static final String RESOURCES_TEAM_ROUTING_PATTERN = "mto.resources.team.*";

    public static final String PRODUCTION_RESOURCES_QUEUE = "mto.production.resources.queue";
    public static final String PRODUCTION_RESOURCES_DEAD_LETTER_EXCHANGE = "mto.production.resources.queue.dlx";
    public static final String PRODUCTION_RESOURCES_DEAD_LETTER_QUEUE = "mto.production.resources.queue.dlq";
    public static final String PRODUCTION_RESOURCES_DEAD_LETTER_ROUTING_KEY = "mto.production.resources.queue.dlq";

    /** El {@code origin} que tienen que traer sus sobres; uno distinto no es suyo y va a la DLQ. */
    public static final String RESOURCES_SOURCE_SERVICE = "mto-resources";

    public static final String ARG_DEAD_LETTER_EXCHANGE = "x-dead-letter-exchange";
    public static final String ARG_DEAD_LETTER_ROUTING_KEY = "x-dead-letter-routing-key";

    private ResourcesSourceRabbitMqNames() {
    }
}
