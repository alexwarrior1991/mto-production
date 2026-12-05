package com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq;

/**
 * Lo que este servicio escucha de los datos maestros de {@code mto-configuration}: su exchange y su clave,
 * que son contrato del emisor, y la cola con su descarte, que son de este servicio porque una cola es de
 * quien la consume.
 *
 * <p>La cola se liga a {@code mto.master-data.#}, como la de {@code mto-stock}: de lo que llega tienen
 * manejador los perfiles, las mensulas, los seccionadores, los aisladores y el borrado de una via, que es
 * de lo que sale <em>que hay que construir</em>; lo demas se registra en el inbox y se ignora.</p>
 */
public final class MasterDataRabbitMqNames {

    /** Exchange de los datos maestros de {@code mto-configuration}. */
    public static final String MASTER_DATA_EXCHANGE = "mto.master-data.exchange";

    /** Todos los datos maestros: lo que no tiene manejador se ignora. */
    public static final String MASTER_DATA_ROUTING_PATTERN = "mto.master-data.#";

    public static final String PRODUCTION_MASTER_DATA_QUEUE = "mto.production.master-data.queue";
    public static final String PRODUCTION_MASTER_DATA_DEAD_LETTER_EXCHANGE = "mto.production.master-data.queue.dlx";
    public static final String PRODUCTION_MASTER_DATA_DEAD_LETTER_QUEUE = "mto.production.master-data.queue.dlq";
    public static final String PRODUCTION_MASTER_DATA_DEAD_LETTER_ROUTING_KEY = "mto.production.master-data.queue.dlq";

    /** El {@code origin} que tienen que traer sus sobres; uno distinto no es suyo y va a la DLQ. */
    public static final String CONFIGURATION_SOURCE_SERVICE = "mto-configuration";

    private MasterDataRabbitMqNames() {
    }
}
