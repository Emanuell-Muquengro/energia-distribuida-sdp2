package ao.ucan.energia.coordinator.participants;

import ao.ucan.energia.contracts.events.ParticipantRole;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Registo de participantes conhecidos pelo Coordinator.
 *
 * CONCORRÊNCIA: o listener Kafka (que recebe heartbeats) e o FailureDetector
 * (que corre de 1 em 1 segundo) acedem a este mapa em threads diferentes.
 * Usamos ConcurrentHashMap.compute(...), que executa a leitura+escrita de uma
 * chave de forma ATÓMICA — nunca há duas actualizações do mesmo nó a meio.
 */
@Component
public class ParticipantRegistry {

    private final ConcurrentHashMap<String, ParticipantStatus> participants = new ConcurrentHashMap<>();

    /**
     * Regista um heartbeat.
     * @return true se o participante estava INDISPONÍVEL e acabou de recuperar.
     */
    public boolean recordHeartbeat(String id, ParticipantRole role, String name, Instant seenAt) {
        return recordHeartbeat(id, role, name, null, seenAt);
    }

    public boolean recordHeartbeat(String id, ParticipantRole role, String name, String url, Instant seenAt) {
        AtomicBoolean recovered = new AtomicBoolean(false);
        participants.compute(id, (key, old) -> {
            if (old != null && !old.available()) {
                recovered.set(true);
            }
            return new ParticipantStatus(id, role, name, url, seenAt, true);
        });
        return recovered.get();
    }

    /**
     * Marca como indisponível SE o último heartbeat for anterior a "deadline".
     * @return o estado anterior, se a mudança aconteceu agora (para publicarmos o evento uma só vez).
     */
    public Optional<ParticipantStatus> markUnavailableIfSilentSince(String id, Instant deadline) {
        AtomicReference<ParticipantStatus> changed = new AtomicReference<>();
        participants.computeIfPresent(id, (key, old) -> {
            if (old.available() && old.lastSeen().isBefore(deadline)) {
                changed.set(old);
                return new ParticipantStatus(old.id(), old.role(), old.name(), old.url(), old.lastSeen(), false);
            }
            return old;
        });
        return Optional.ofNullable(changed.get());
    }

    public Collection<ParticipantStatus> all() {
        return participants.values();
    }

    public Optional<ParticipantStatus> find(String id) {
        return Optional.ofNullable(participants.get(id));
    }

    public boolean isAvailable(String id) {
        ParticipantStatus p = participants.get(id);
        return p != null && p.available();
    }

    /** Primeiro participante disponível com este papel (ex.: a Central). */
    public Optional<ParticipantStatus> findAvailable(ParticipantRole role) {
        return participants.values().stream()
                .filter(p -> p.role() == role && p.available())
                .findFirst();
    }
}
