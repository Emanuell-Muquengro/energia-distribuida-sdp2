package ao.ucan.energia.contracts.kafka;

/**
 * Tópicos Kafka do sistema. Agrupamos eventos por "assunto":
 * eventos do mesmo emissor e do mesmo tópico ficam na mesma partição
 * (a chave é o sourceId), por isso chegam POR ORDEM.
 */
public final class Topics {

    /** PRODUCTION/CONSUMPTION/STORAGE_UPDATED, SURPLUS/DEFICIT_DETECTED */
    public static final String NODE_STATE = "energy.node-state";

    /** REQUEST_CREATED (pedidos) e OFFER_CREATED (ofertas) */
    public static final String MARKET = "energy.market";

    /** ALLOCATION_PROPOSED e ALLOCATION_CONFIRMED */
    public static final String ALLOCATIONS = "energy.allocations";

    /** NODE_HEARTBEAT, ENERGY_NODE_UNAVAILABLE, ENERGY_NODE_RECOVERED */
    public static final String NODE_STATUS = "energy.node-status";

    /** 3 partições: permite processar em paralelo eventos de nós diferentes. */
    public static final int PARTITIONS = 3;

    private Topics() {
    }
}
