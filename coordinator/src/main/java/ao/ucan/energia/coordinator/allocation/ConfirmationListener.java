package ao.ucan.energia.coordinator.allocation;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.kafka.EventCodec;
import ao.ucan.energia.contracts.kafka.EventGuard;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.AllocationConfirmed;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Recebe as confirmações (ENERGY_ALLOCATION_CONFIRMED) dos participantes. */
@Component
public class ConfirmationListener {

    private final EventCodec codec;
    private final EventGuard guard;
    private final AllocationCoordinator coordinator;

    public ConfirmationListener(EventCodec codec, EventGuard guard, AllocationCoordinator coordinator) {
        this.codec = codec;
        this.guard = guard;
        this.coordinator = coordinator;
    }

    @KafkaListener(topics = Topics.ALLOCATIONS)
    public void onMessage(String json) {
        EventEnvelope event = codec.fromJson(json);
        if (event.type() != EventType.ENERGY_ALLOCATION_CONFIRMED || guard.check(event) != EventGuard.Verdict.ACCEPT) {
            return;
        }
        coordinator.onConfirmation(codec.payload(event, AllocationConfirmed.class));
    }
}
