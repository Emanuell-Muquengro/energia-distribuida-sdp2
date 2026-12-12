package ao.ucan.energia.contracts.events;

/**
 * Tipos de evento trocados via Kafka.
 * Os 10 primeiros são os sugeridos no enunciado (secção 10).
 * NODE_HEARTBEAT e ENERGY_NODE_RECOVERED são extras nossos, necessários
 * para a detecção e recuperação de falhas (demonstração 10).
 */
public enum EventType {
    ENERGY_PRODUCTION_UPDATED,   // actualização da produção
    ENERGY_CONSUMPTION_UPDATED,  // actualização do consumo
    ENERGY_SURPLUS_DETECTED,     // identificação de excedente
    ENERGY_DEFICIT_DETECTED,     // identificação de défice
    ENERGY_REQUEST_CREATED,      // pedido de energia
    ENERGY_OFFER_CREATED,        // disponibilização de excedente
    ENERGY_ALLOCATION_PROPOSED,  // proposta de alocação
    ENERGY_ALLOCATION_CONFIRMED, // confirmação de alocação
    ENERGY_STORAGE_UPDATED,      // actualização do armazenamento
    ENERGY_NODE_UNAVAILABLE,     // indisponibilidade de um nó

    NODE_HEARTBEAT,              // "estou vivo", enviado periodicamente
    ENERGY_NODE_RECOVERED        // um nó indisponível voltou
}
