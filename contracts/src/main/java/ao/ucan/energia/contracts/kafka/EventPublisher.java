package ao.ucan.energia.contracts.kafka;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Ponto único para publicar eventos no Kafka.
 */
@Component
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final EventCodec codec;
    private final ParticipantIdentity me;

    /*
     * Número de sequência deste emissor.
     * Começa no instante de arranque (em microssegundos) e vai incrementando.
     * Assim, mesmo que o processo reinicie, as novas sequências continuam
     * MAIORES que as antigas e os outros não as confundem com eventos atrasados.
     * AtomicLong: vários threads podem publicar ao mesmo tempo sem repetir números.
     */
    private final AtomicLong sequence = new AtomicLong(System.currentTimeMillis() * 1000);

    public EventPublisher(KafkaTemplate<String, String> kafka, EventCodec codec, ParticipantIdentity me) {
        this.kafka = kafka;
        this.codec = codec;
        this.me = me;
    }

    public EventEnvelope publish(String topic, EventType type, Object payload) {
        return publish(topic, type, payload, null);
    }

    /**
     * Publica usando o NOSSO id como chave de partição:
     * todos os eventos deste emissor neste tópico ficam na mesma partição → ordem garantida.
     */
    public EventEnvelope publish(String topic, EventType type, Object payload, String correlationId) {
        EventEnvelope envelope = codec.wrap(type, me, sequence.incrementAndGet(), correlationId, payload);
        kafka.send(topic, me.id(), codec.toJson(envelope))
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.warn("Falha ao publicar {} em {}: {}", type, topic, error.getMessage());
                    } else {
                        log.debug("Publicado {} (seq={}) em {}", type, envelope.sequence(), topic);
                    }
                });
        return envelope;
    }
}
