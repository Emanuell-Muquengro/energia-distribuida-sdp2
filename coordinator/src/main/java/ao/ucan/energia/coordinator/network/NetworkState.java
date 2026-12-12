package ao.ucan.energia.coordinator.network;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.kafka.EventCodec;
import ao.ucan.energia.contracts.payload.*;
import ao.ucan.energia.coordinator.participants.ParticipantRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Visão GLOBAL da rede que o Coordinator constrói a partir dos eventos Kafka.
 *
 * Gestão de estado distribuído: cada nó é a fonte de verdade do SEU estado;
 * o Coordinator mantém apenas uma cópia (eventualmente consistente) actualizada pelos eventos.
 *
 * "dirty" = houve uma mudança relevante desde a última ronda de alocação.
 * Os listeners (3 threads) só marcam dirty; quem calcula é o AllocationCoordinator (1 thread).
 */
@Component
public class NetworkState {

    private static final Logger log = LoggerFactory.getLogger(NetworkState.class);

    private final ConcurrentHashMap<String, NodeEnergyState> states = new ConcurrentHashMap<>();
    private final AtomicBoolean dirty = new AtomicBoolean(false);
    private final AtomicReference<String> dirtyReason = new AtomicReference<>("");
    private final ParticipantRegistry registry;

    public NetworkState(ParticipantRegistry registry) {
        this.registry = registry;
    }

    /** Aplica um evento do tópico energy.node-state. */
    public void apply(EventEnvelope e, EventCodec codec) {
        AtomicBoolean changed = new AtomicBoolean(false);
        states.compute(e.sourceId(), (id, old) -> {
            NodeEnergyState s = old != null ? old : NodeEnergyState.empty(id, e.sourceRole());
            NodeEnergyState n = switch (e.type()) {
                case ENERGY_PRODUCTION_UPDATED -> s.withProduction(codec.payload(e, ProductionUpdated.class).producedKwh());
                case ENERGY_CONSUMPTION_UPDATED -> s.withConsumption(codec.payload(e, ConsumptionUpdated.class).consumedKwh());
                case ENERGY_STORAGE_UPDATED -> {
                    StorageUpdated st = codec.payload(e, StorageUpdated.class);
                    yield s.withStorage(st.storedKwh(), st.capacityKwh());
                }
                case ENERGY_SURPLUS_DETECTED -> s.withBalance(codec.payload(e, SurplusDetected.class).surplusKwh(), 0, List.of());
                case ENERGY_DEFICIT_DETECTED -> {
                    DeficitDetected d = codec.payload(e, DeficitDetected.class);
                    yield s.withBalance(0, d.deficitKwh(), d.unmetByPriority());
                }
                default -> s;
            };
            if (n.balanceDiffers(s)) {
                changed.set(true);
            }
            return n;
        });
        if (changed.get()) {
            NodeEnergyState s = states.get(e.sourceId());
            log.info("📥 {} → excedente {} kWh, défice {} kWh", e.sourceId(), s.surplusKwh(), s.deficitKwh());
            markDirty("balanço de " + e.sourceId() + " mudou");
        }
    }

    public void markDirty(String reason) {
        dirtyReason.set(reason);
        dirty.set(true);
    }

    /** Lê e limpa a flag de forma atómica: só UMA ronda consome cada mudança. */
    public Optional<String> consumeDirty() {
        return dirty.compareAndSet(true, false) ? Optional.of(dirtyReason.get()) : Optional.empty();
    }

    /** Consumer Nodes que estão disponíveis (os indisponíveis ficam fora da alocação). */
    public List<NodeEnergyState> availableConsumerNodes() {
        return states.values().stream()
                .filter(s -> s.role() == ParticipantRole.CONSUMER_NODE)
                .filter(s -> registry.isAvailable(s.id()))
                .sorted((a, b) -> a.id().compareTo(b.id()))
                .toList();
    }

    public Optional<NodeEnergyState> get(String id) {
        return Optional.ofNullable(states.get(id));
    }

    public Collection<NodeEnergyState> all() {
        return states.values();
    }
}
