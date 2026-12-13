package ao.ucan.energia.contracts.kafka;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

/**
 * Converte eventos de/para JSON.
 * Enviamos as mensagens como texto JSON (String) — assim qualquer pessoa
 * consegue ler as mensagens no Kafka UI e o formato é independente da linguagem.
 */
@Component
public class EventCodec {

    // Jackson 3: suporta records e java.time (Instant) sem configuração extra.
    // Ignoramos campos desconhecidos EXPLICITAMENTE: se um emissor usar uma versão mais nova
    // do contrato (com campos a mais), os outros continuam a conseguir ler (evolução do contrato).
    private final JsonMapper mapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** Cria um envelope novo com eventId único e o payload convertido para JSON. */
    public EventEnvelope wrap(EventType type, ParticipantIdentity source, long sequence,
                              String correlationId, Object payload) {
        return new EventEnvelope(
                UUID.randomUUID(),
                type,
                source.id(),
                source.role(),
                sequence,
                Instant.now(),
                correlationId,
                mapper.valueToTree(payload)
        );
    }

    public String toJson(EventEnvelope envelope) {
        return mapper.writeValueAsString(envelope);
    }

    public EventEnvelope fromJson(String json) {
        return mapper.readValue(json, EventEnvelope.class);
    }

    /** Lê o payload do envelope como a classe pretendida (ex.: Heartbeat.class). */
    public <T> T payload(EventEnvelope envelope, Class<T> payloadType) {
        return mapper.treeToValue(envelope.payload(), payloadType);
    }
}
