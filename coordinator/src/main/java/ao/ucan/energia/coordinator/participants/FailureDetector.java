package ao.ucan.energia.coordinator.participants;

import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.kafka.EventPublisher;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.NodeUnavailable;
import ao.ucan.energia.coordinator.leader.LeaderElection;
import ao.ucan.energia.coordinator.network.NetworkState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Detecção de falhas por TIMEOUT de heartbeat.
 * Não conseguimos distinguir "o nó morreu" de "a rede está lenta" (falácias 1 e 2!),
 * por isso usamos um tempo limite: sem notícias durante X ms → consideramos indisponível.
 */
@Component
public class FailureDetector {

    private static final Logger log = LoggerFactory.getLogger(FailureDetector.class);

    private final ParticipantRegistry registry;
    private final EventPublisher publisher;
    private final NetworkState network;
    private final LeaderElection election;
    private final long timeoutMs;

    public FailureDetector(ParticipantRegistry registry, EventPublisher publisher, NetworkState network,
                           LeaderElection election,
                           @Value("${energia.failure-timeout-ms:6000}") long timeoutMs) {
        this.election = election;
        this.registry = registry;
        this.publisher = publisher;
        this.network = network;
        this.timeoutMs = timeoutMs;
    }

    @Scheduled(fixedRate = 1000)
    public void check() {
        Instant deadline = Instant.now().minusMillis(timeoutMs);
        for (ParticipantStatus p : registry.all()) {
            registry.markUnavailableIfSilentSince(p.id(), deadline).ifPresent(old -> {
                log.warn("❌ {} ({}) INDISPONÍVEL — último heartbeat em {}", old.id(), old.name(), old.lastSeen());
                // Todas as instâncias actualizam o seu registo; só o líder anuncia à rede (evita eventos repetidos)
                if (election.isLeader()) {
                    publisher.publish(Topics.NODE_STATUS, EventType.ENERGY_NODE_UNAVAILABLE,
                            new NodeUnavailable(old.id(), old.lastSeen()));
                }
                // A rede mudou: as alocações têm de ser recalculadas sem este participante
                network.markDirty(old.id() + " indisponível");
            });
        }
    }
}
