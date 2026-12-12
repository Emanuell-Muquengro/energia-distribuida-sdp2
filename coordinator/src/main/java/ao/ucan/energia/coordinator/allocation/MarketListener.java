package ao.ucan.energia.coordinator.allocation;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.kafka.EventCodec;
import ao.ucan.energia.contracts.kafka.EventGuard;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.EnergyOffer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Recebe as ofertas (ENERGY_OFFER_CREATED) da Central. */
@Component
public class MarketListener {

    private final EventCodec codec;
    private final EventGuard guard;
    private final AllocationCoordinator coordinator;

    public MarketListener(EventCodec codec, EventGuard guard, AllocationCoordinator coordinator) {
        this.codec = codec;
        this.guard = guard;
        this.coordinator = coordinator;
    }

    @KafkaListener(topics = Topics.MARKET)
    public void onMessage(String json) {
        EventEnvelope event = codec.fromJson(json);
        if (event.type() != EventType.ENERGY_OFFER_CREATED || guard.check(event) != EventGuard.Verdict.ACCEPT) {
            return;
        }
        coordinator.onOffer(codec.payload(event, EnergyOffer.class));
    }
}
