package ao.ucan.energia.contracts.kafka;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.payload.DeficitDetected;
import ao.ucan.energia.contracts.payload.PriorityDemand;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** O contrato JSON tem de sobreviver à ida e volta (serializar → desserializar). */
class EventCodecTest {

    private final EventCodec codec = new EventCodec();

    @Test
    void envelopeEPayloadSobrevivemAIdaEVolta() {
        ParticipantIdentity me = new ParticipantIdentity("node-b", ParticipantRole.CONSUMER_NODE, "Escola");
        DeficitDetected payload = new DeficitDetected(0.8, List.of(new PriorityDemand(3, 0.7), new PriorityDemand(4, 0.1)));

        EventEnvelope original = codec.wrap(EventType.ENERGY_DEFICIT_DETECTED, me, 42, "R1", payload);
        String json = codec.toJson(original);
        EventEnvelope back = codec.fromJson(json);

        assertEquals(original.eventId(), back.eventId());
        assertEquals(EventType.ENERGY_DEFICIT_DETECTED, back.type());
        assertEquals("node-b", back.sourceId());
        assertEquals(42, back.sequence());
        assertEquals("R1", back.correlationId());
        assertEquals(payload, codec.payload(back, DeficitDetected.class));
    }

    @Test
    void camposDesconhecidosSaoIgnorados() {
        // um emissor com uma versão MAIS NOVA do contrato pode enviar campos extra
        String json = """
                {"eventId":"7f1d1c1e-0000-4000-8000-000000000001","type":"NODE_HEARTBEAT","sourceId":"x",
                 "sourceRole":"CENTRAL","sequence":1,"occurredAt":"2026-12-13T10:00:00Z",
                 "correlationId":null,"payload":{"role":"CENTRAL","name":"C"},"campoNovo":123}""";
        EventEnvelope e = codec.fromJson(json);
        assertEquals("x", e.sourceId());
    }
}
