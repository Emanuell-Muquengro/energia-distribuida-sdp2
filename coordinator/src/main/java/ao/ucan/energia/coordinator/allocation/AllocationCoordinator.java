package ao.ucan.energia.coordinator.allocation;

import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.kafka.EventPublisher;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.AllocationConfirmed;
import ao.ucan.energia.contracts.payload.AllocationProposed;
import ao.ucan.energia.contracts.payload.EnergyOffer;
import ao.ucan.energia.contracts.payload.EnergyRequest;
import ao.ucan.energia.coordinator.network.NetworkState;
import ao.ucan.energia.coordinator.network.NodeEnergyState;
import ao.ucan.energia.coordinator.leader.LeaderElection;
import ao.ucan.energia.coordinator.participants.ParticipantRegistry;
import ao.ucan.energia.coordinator.participants.ParticipantStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Orquestra as rondas de alocação (secção 6: "calcular a distribuição dos recursos").
 *
 * Fluxo de uma ronda:
 *   1. Fotografia dos nós disponíveis → AllocationEngine.planPeerToPeer
 *   2. Publica ENERGY_ALLOCATION_PROPOSED (um por alocação) → os nós confirmam
 *   3. Se ficou défice: ENERGY_REQUEST_CREATED à Central (assíncrono!)
 *   4. Quando chega ENERGY_OFFER_CREATED: distribui a oferta por prioridade
 *   5. O que sobrar sem energia → INSUFICIÊNCIA (prioridades mais baixas cortadas)
 *
 * CONCORRÊNCIA: o agendador (rondas), os listeners Kafka (ofertas e confirmações) e a API REST
 * chamam métodos desta classe em threads diferentes → todos os métodos que tocam na ronda
 * são synchronized (um de cada vez).
 */
@Service
public class AllocationCoordinator {

    private static final Logger log = LoggerFactory.getLogger(AllocationCoordinator.class);
    private static final int HISTORY_SIZE = 10;

    private final NetworkState network;
    private final ParticipantRegistry registry;
    private final AllocationEngine engine;
    private final EventPublisher publisher;
    private final LeaderElection election;
    private final ParticipantIdentity me;
    private final long centralTimeoutMs;

    private AllocationRound current;
    private final Deque<AllocationRound> history = new ArrayDeque<>();
    private long roundCounter = 0;

    public AllocationCoordinator(NetworkState network, ParticipantRegistry registry, AllocationEngine engine,
                                 EventPublisher publisher, LeaderElection election, ParticipantIdentity me,
                                 @Value("${energia.central-timeout-ms:5000}") long centralTimeoutMs) {
        this.election = election;
        this.me = me;
        this.network = network;
        this.registry = registry;
        this.engine = engine;
        this.publisher = publisher;
        this.centralTimeoutMs = centralTimeoutMs;
    }

    /**
     * De X em X segundos: se algo mudou na rede, faz uma nova ronda (reavaliação dinâmica).
     * Só o LÍDER faz rondas. Um Coordinator em standby continua a receber eventos e a manter
     * o estado da rede actualizado, mas não age — está pronto para assumir (failover).
     */
    @Scheduled(initialDelay = 5000, fixedDelayString = "${energia.round-interval-ms:3000}")
    public void maybeRunRound() {
        if (!election.isLeader()) {
            network.consumeDirty();          // standby: descarta a flag (o líder trata da mudança)
            return;
        }
        if (election.consumeTakeover()) {    // acabou de assumir: reavalia já a rede inteira
            network.consumeDirty();
            runRound(me.id() + " assumiu a liderança");
            return;
        }
        network.consumeDirty().ifPresent(this::runRound);
    }

    public synchronized AllocationRound.RoundView runRound(String reason) {
        List<NodeEnergyState> nodes = network.availableConsumerNodes();
        String roundId = "R" + (++roundCounter) + "-" + Long.toString(System.currentTimeMillis(), 36);
        log.debug("Ronda executada por {}", me.id());
        AllocationRound round = new AllocationRound(roundId, reason);
        round.setTotals(
                AllocationEngine.round(nodes.stream().mapToDouble(NodeEnergyState::surplusKwh).sum()),
                AllocationEngine.round(nodes.stream().mapToDouble(NodeEnergyState::deficitKwh).sum()));

        PeerPlan plan = engine.planPeerToPeer(nodes);
        plan.allocations().forEach(a -> propose(round, a));

        log.info("🔄 Ronda {} ({}): {} nós, excedente total {} kWh, défice total {} kWh, {} alocações entre nós",
                roundId, reason, nodes.size(), round.view().totalSurplusKwh(), round.view().totalDeficitKwh(),
                plan.allocations().size());

        if (plan.remaining().isEmpty()) {
            round.complete(List.of(), "Défices cobertos pelos excedentes da rede");
        } else {
            Optional<ParticipantStatus> central = registry.findAvailable(ParticipantRole.CENTRAL);
            double missing = AllocationEngine.totalKwh(plan.remaining());
            if (central.isPresent()) {
                String requestId = roundId + "-REQ";
                int topPriority = plan.remaining().get(0).priority();
                round.waitForCentral(requestId, missing, plan.remaining());
                publisher.publish(Topics.MARKET, EventType.ENERGY_REQUEST_CREATED,
                        new EnergyRequest(requestId, me.id(), missing, topPriority), roundId);
                log.info("🏭 Excedentes insuficientes: pedido de {} kWh à Central ({})", missing, requestId);
            } else {
                finishWithInsufficiency(round, plan.remaining(), "Central indisponível");
            }
        }
        rememberRound(round);
        return round.view();
    }

    /** Resposta da Central (chega por Kafka, noutra thread). */
    public synchronized void onOffer(EnergyOffer offer) {
        AllocationRound round = current;
        if (round == null || round.status() != AllocationRound.Status.WAITING_CENTRAL
                || !offer.inReplyToRequestId().equals(round.centralRequestId())) {
            log.info("Oferta {} ignorada (ronda já terminou ou foi substituída)", offer.offerId());
            return;
        }
        round.setCentralOffered(offer.kwh());
        CentralPlan cp = engine.allocateFromCentral(offer.providerId(), round.pendingForCentral(), offer.kwh());
        cp.allocations().forEach(a -> propose(round, a));
        log.info("🏭 Central ofereceu {} kWh → {} alocações", offer.kwh(), cp.allocations().size());
        if (cp.unmet().isEmpty()) {
            round.complete(List.of(), "Défices cobertos (rede + reserva central)");
        } else {
            finishWithInsufficiency(round, cp.unmet(), "Excedentes e reserva central insuficientes");
        }
    }

    /** Confirmação (ou recusa) de um participante. */
    public synchronized void onConfirmation(AllocationConfirmed c) {
        AllocationEntry entry = findEntry(c.allocationId());
        if (entry == null) {
            return;
        }
        entry.confirm(c.participantId(), c.accepted(), c.reason());
        if (!c.accepted()) {
            log.warn("⛔ Alocação {} recusada por {}: {} → nova reavaliação", c.allocationId(), c.participantId(), c.reason());
            network.markDirty("alocação recusada por " + c.participantId());
        }
    }

    /** Se a Central não responder a tempo, não ficamos bloqueados à espera para sempre. */
    @Scheduled(fixedRate = 1000)
    public synchronized void checkCentralTimeout() {
        AllocationRound round = current;
        if (round != null && round.status() == AllocationRound.Status.WAITING_CENTRAL
                && round.startedAt().plusMillis(centralTimeoutMs).isBefore(Instant.now())) {
            finishWithInsufficiency(round, round.pendingForCentral(), "Central não respondeu a tempo");
        }
    }

    public synchronized Optional<AllocationRound.RoundView> currentView() {
        return Optional.ofNullable(current).map(AllocationRound::view);
    }

    public synchronized List<AllocationRound.RoundView> historyView() {
        return history.stream().map(AllocationRound::view).toList();
    }

    // ------------------------------------------------------------------

    private void propose(AllocationRound round, PlannedAllocation a) {
        String allocationId = UUID.randomUUID().toString().substring(0, 8);
        round.add(new AllocationEntry(allocationId, a));
        publisher.publish(Topics.ALLOCATIONS, EventType.ENERGY_ALLOCATION_PROPOSED,
                new AllocationProposed(allocationId, round.roundId(), a.providerId(), a.consumerId(), a.kwh(), a.priority()),
                round.roundId());
        log.info("   ➜ {} envia {} kWh a {} (prioridade {})", a.providerId(), a.kwh(), a.consumerId(), a.priority());
    }

    private void finishWithInsufficiency(AllocationRound round, List<Demand> unmet, String why) {
        round.complete(unmet, why);
        String detail = unmet.stream()
                .map(d -> d.nodeId() + " P" + d.priority() + ": " + d.kwh() + " kWh")
                .collect(Collectors.joining(", "));
        log.warn("⚠️ INSUFICIÊNCIA ENERGÉTICA ({}) — por satisfazer: {}", why, detail);
    }

    private AllocationEntry findEntry(String allocationId) {
        if (current != null && current.entry(allocationId) != null) {
            return current.entry(allocationId);
        }
        for (AllocationRound r : history) {
            if (r.entry(allocationId) != null) {
                return r.entry(allocationId);
            }
        }
        return null;
    }

    private void rememberRound(AllocationRound round) {
        current = round;
        history.addFirst(round);
        while (history.size() > HISTORY_SIZE) {
            history.removeLast();
        }
    }
}
