package ao.ucan.energia.coordinator.network;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.kafka.EventCodec;
import ao.ucan.energia.contracts.kafka.EventGuard;
import ao.ucan.energia.contracts.kafka.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Recolhe produção, consumo, armazenamento, excedentes e défices de todos os participantes. */
@Component
public class NodeStateListener {

    private static final Logger log = LoggerFactory.getLogger(NodeStateListener.class);

    private final EventCodec codec;
    private final EventGuard guard;
    private final NetworkState network;

    public NodeStateListener(EventCodec codec, EventGuard guard, NetworkState network) {
        this.codec = codec;
        this.guard = guard;
        this.network = network;
    }

    @KafkaListener(topics = Topics.NODE_STATE)
    public void onMessage(String json) {
        EventEnvelope event = codec.fromJson(json);
        EventGuard.Verdict verdict = guard.check(event);
        if (verdict != EventGuard.Verdict.ACCEPT) {
            log.info("🔁 Evento {} de {} ignorado: {}", event.type(), event.sourceId(), verdict);
            return;
        }
        network.apply(event, codec);
    }
}
