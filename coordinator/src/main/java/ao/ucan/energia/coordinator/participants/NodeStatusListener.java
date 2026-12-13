package ao.ucan.energia.coordinator.participants;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.kafka.EventCodec;
import ao.ucan.energia.contracts.kafka.EventGuard;
import ao.ucan.energia.contracts.kafka.EventPublisher;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.Heartbeat;
import ao.ucan.energia.contracts.payload.NodeRecovered;
import ao.ucan.energia.coordinator.leader.LeaderElection;
import ao.ucan.energia.coordinator.network.NetworkState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Consome o tópico energy.node-status e mantém o registo de participantes actualizado.
 */
@Component
public class NodeStatusListener {

    private static final Logger log = LoggerFactory.getLogger(NodeStatusListener.class);

    private final EventCodec codec;
    private final EventGuard guard;
    private final ParticipantRegistry registry;
    private final EventPublisher publisher;
    private final ParticipantIdentity me;
    private final NetworkState network;
    private final LeaderElection election;

    public NodeStatusListener(EventCodec codec, EventGuard guard, ParticipantRegistry registry,
                              EventPublisher publisher, ParticipantIdentity me, NetworkState network,
                              LeaderElection election) {
        this.network = network;
        this.election = election;
        this.codec = codec;
        this.guard = guard;
        this.registry = registry;
        this.publisher = publisher;
        this.me = me;
    }

    @KafkaListener(topics = Topics.NODE_STATUS)
    public void onMessage(String json) {
        EventEnvelope event = codec.fromJson(json);

        // Só nos interessam heartbeats de OUTROS participantes
        if (event.type() != EventType.NODE_HEARTBEAT || event.sourceId().equals(me.id())) {
            return;
        }
        EventGuard.Verdict verdict = guard.check(event);
        if (verdict != EventGuard.Verdict.ACCEPT) {
            log.debug("Heartbeat ignorado de {}: {}", event.sourceId(), verdict);
            return;
        }

        Heartbeat hb = codec.payload(event, Heartbeat.class);
        // Usamos o relógio do Coordinator (Instant.now()) e não o do emissor:
        // os relógios de máquinas diferentes nunca estão perfeitamente sincronizados.
        boolean recovered = registry.recordHeartbeat(event.sourceId(), hb.role(), hb.name(), hb.url(), Instant.now());

        if (recovered) {
            log.info("✅ {} ({}) RECUPEROU", event.sourceId(), hb.name());
            if (election.isLeader()) {
                publisher.publish(Topics.NODE_STATUS, EventType.ENERGY_NODE_RECOVERED, new NodeRecovered(event.sourceId()));
            }
            network.markDirty(event.sourceId() + " recuperou");
        }
    }
}
