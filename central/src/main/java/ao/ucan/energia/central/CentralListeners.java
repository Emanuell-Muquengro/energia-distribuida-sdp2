package ao.ucan.energia.central;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.kafka.EventCodec;
import ao.ucan.energia.contracts.kafka.EventGuard;
import ao.ucan.energia.contracts.kafka.EventPublisher;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.AllocationConfirmed;
import ao.ucan.energia.contracts.payload.AllocationProposed;
import ao.ucan.energia.contracts.payload.EnergyRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class CentralListeners {

    private static final Logger log = LoggerFactory.getLogger(CentralListeners.class);

    private final EventCodec codec;
    private final EventGuard guard;
    private final CentralService service;
    private final EventPublisher publisher;
    private final ParticipantIdentity me;

    public CentralListeners(EventCodec codec, EventGuard guard, CentralService service,
                            EventPublisher publisher, ParticipantIdentity me) {
        this.codec = codec;
        this.guard = guard;
        this.service = service;
        this.publisher = publisher;
        this.me = me;
    }

    /** Pedidos de energia (vêm do Coordinator). */
    @KafkaListener(topics = Topics.MARKET)
    public void onMarket(String json) {
        EventEnvelope event = codec.fromJson(json);
        if (event.type() != EventType.ENERGY_REQUEST_CREATED || guard.check(event) != EventGuard.Verdict.ACCEPT) {
            return;
        }
        service.handleRequest(codec.payload(event, EnergyRequest.class), event.correlationId());
    }

    /** Alocações em que a Central é a fornecedora → confirma. */
    @KafkaListener(topics = Topics.ALLOCATIONS)
    public void onAllocation(String json) {
        EventEnvelope event = codec.fromJson(json);
        if (event.type() != EventType.ENERGY_ALLOCATION_PROPOSED) {
            return;
        }
        AllocationProposed a = codec.payload(event, AllocationProposed.class);
        if (!me.id().equals(a.providerId()) || guard.check(event) != EventGuard.Verdict.ACCEPT) {
            return;
        }
        publisher.publish(Topics.ALLOCATIONS, EventType.ENERGY_ALLOCATION_CONFIRMED,
                new AllocationConfirmed(a.allocationId(), me.id(), true, "fornecido pela reserva central"), a.roundId());
        log.info("🏭 Fornecimento confirmado: {} kWh para {} (prioridade {})", a.kwh(), a.consumerId(), a.priority());
    }
}
