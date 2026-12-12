package ao.ucan.energia.contracts.kafka;

import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.payload.Heartbeat;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Envia periodicamente "estou vivo". Se o Coordinator deixar de receber
 * heartbeats de um participante durante algum tempo, considera-o indisponível.
 */
@Component
public class HeartbeatPublisher {

    private final EventPublisher publisher;
    private final ParticipantIdentity me;

    public HeartbeatPublisher(EventPublisher publisher, ParticipantIdentity me) {
        this.publisher = publisher;
        this.me = me;
    }

    @Scheduled(fixedRateString = "${energia.heartbeat-interval-ms:2000}")
    public void beat() {
        publisher.publish(Topics.NODE_STATUS, EventType.NODE_HEARTBEAT, new Heartbeat(me.role(), me.name()));
    }
}
