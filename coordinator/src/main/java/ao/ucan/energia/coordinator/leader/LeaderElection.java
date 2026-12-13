package ao.ucan.energia.coordinator.leader;

import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.coordinator.participants.ParticipantRegistry;
import ao.ucan.energia.coordinator.participants.ParticipantStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * FAILOVER ACTIVO-PASSIVO com eleição de líder.
 *
 * Podem correr vários Coordinators. Todos recebem todos os eventos (grupo Kafka próprio),
 * por isso todos têm o estado completo da rede ("hot standby"). Mas só UM age: o LÍDER.
 *
 * Regra de eleição (determinística, sem trocar mensagens extra):
 *   entre os Coordinators DISPONÍVEIS (pelos heartbeats que já existem), o de MENOR id é o líder.
 *
 * Failover: se o líder deixa de enviar heartbeats (6 s), deixa de estar disponível
 *           → o seguinte passa a ser o menor id → assume e faz logo uma ronda.
 * Arranque: durante os primeiros segundos uma instância NÃO se candidata — primeiro "ouve"
 *           a rede para saber se já existe líder (evita dois líderes ao mesmo tempo).
 *
 * Limitação (CAP): numa partição de rede em que os Coordinators não se vêem mas vêem os nós,
 * ambos se poderiam achar líderes ("split-brain"). Resolver isso exige consenso (ex.: Raft,
 * que é o que o próprio Kafka usa no modo KRaft).
 */
@Component
public class LeaderElection {

    private static final Logger log = LoggerFactory.getLogger(LeaderElection.class);

    private final ParticipantRegistry registry;
    private final ParticipantIdentity me;
    private final long startupGraceMs;

    /**
     * Início do período de escuta. NÃO é o instante em que o objecto é criado: o arranque do Spring
     * demora vários segundos e, nesse tempo, ainda não estamos a receber heartbeats do Kafka.
     * Começa na PRIMEIRA avaliação, que só corre depois de a aplicação estar pronta.
     */
    private Instant listeningSince;

    private boolean leader;
    private boolean takeoverPending;
    private String currentLeaderId;

    public LeaderElection(ParticipantRegistry registry, ParticipantIdentity me,
                          @Value("${energia.leader-startup-grace-ms:6000}") long startupGraceMs) {
        this.registry = registry;
        this.me = me;
        this.startupGraceMs = startupGraceMs;
    }

    @Scheduled(fixedRate = 1000)
    public synchronized void evaluate() {
        if (listeningSince == null) {
            listeningSince = Instant.now();
        }
        if (isListening()) {
            currentLeaderId = otherAvailableCoordinators().stream().findFirst().orElse(null);
            return; // ainda a "ouvir" a rede
        }
        String leaderId = Stream.concat(Stream.of(me.id()), otherAvailableCoordinators().stream())
                .min(Comparator.naturalOrder())
                .orElse(me.id());
        boolean nowLeader = leaderId.equals(me.id());

        if (nowLeader && !leader) {
            log.warn("👑 {} ASSUMIU A LIDERANÇA{}", me.id(),
                    currentLeaderId != null && !currentLeaderId.equals(me.id()) ? " (failover: " + currentLeaderId + " deixou de responder)" : "");
            takeoverPending = true;
        } else if (!nowLeader && leader) {
            log.warn("↪️ {} passou a STANDBY — líder actual: {}", me.id(), leaderId);
            takeoverPending = false;
        }
        leader = nowLeader;
        currentLeaderId = leaderId;
    }

    public synchronized boolean isLeader() {
        return leader;
    }

    /** true UMA vez, logo após esta instância se tornar líder (para fazer uma ronda imediata). */
    public synchronized boolean consumeTakeover() {
        boolean t = takeoverPending;
        takeoverPending = false;
        return t;
    }

    public synchronized LeaderView view() {
        return new LeaderView(me.id(), leader, currentLeaderId, isListening(), otherAvailableCoordinators());
    }

    private boolean isListening() {
        return listeningSince == null || Instant.now().isBefore(listeningSince.plusMillis(startupGraceMs));
    }

    private List<String> otherAvailableCoordinators() {
        return registry.all().stream()
                .filter(p -> p.role() == ParticipantRole.COORDINATOR && p.available())
                .map(ParticipantStatus::id)
                .filter(id -> !id.equals(me.id()))
                .sorted()
                .toList();
    }

    public record LeaderView(String instanceId, boolean leader, String leaderId, boolean listening,
                             List<String> otherCoordinators) {
    }
}
