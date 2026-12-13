package ao.ucan.energia.contracts.kafka;

import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.payload.Heartbeat;
import org.springframework.beans.factory.annotation.Value;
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
    private final String publicUrl;

    /**
     * energia.public-url: endereço pelo qual o browser chega a este serviço.
     * Por defeito http://localhost:<porta>; num servidor real seria o IP/nome da máquina.
     */
    public HeartbeatPublisher(EventPublisher publisher, ParticipantIdentity me,
                              @Value("${energia.public-url:http://localhost:${server.port:8080}}") String publicUrl) {
        this.publisher = publisher;
        this.me = me;
        this.publicUrl = publicUrl;
    }

    @Scheduled(fixedRateString = "${energia.heartbeat-interval-ms:2000}")
    public void beat() {
        publisher.publish(Topics.NODE_STATUS, EventType.NODE_HEARTBEAT, new Heartbeat(me.role(), me.name(), publicUrl));
    }
}
