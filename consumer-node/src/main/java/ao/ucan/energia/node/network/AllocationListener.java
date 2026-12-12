package ao.ucan.energia.node.network;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.kafka.EventCodec;
import ao.ucan.energia.contracts.kafka.EventGuard;
import ao.ucan.energia.contracts.kafka.EventPublisher;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.AllocationConfirmed;
import ao.ucan.energia.contracts.payload.AllocationProposed;
import ao.ucan.energia.node.balance.BalanceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Recebe as propostas de alocação do Coordinator e responde com ENERGY_ALLOCATION_CONFIRMED.
 * Cada nó recebe TODAS as propostas (grupo Kafka próprio) e só reage às que lhe dizem respeito.
 */
@Component
public class AllocationListener {

    private static final Logger log = LoggerFactory.getLogger(AllocationListener.class);

    private final EventCodec codec;
    private final EventGuard guard;
    private final EventPublisher publisher;
    private final ParticipantIdentity me;
    private final AllocationLedger ledger;
    private final BalanceService balance;

    public AllocationListener(EventCodec codec, EventGuard guard, EventPublisher publisher,
                              ParticipantIdentity me, AllocationLedger ledger, BalanceService balance) {
        this.codec = codec;
        this.guard = guard;
        this.publisher = publisher;
        this.me = me;
        this.ledger = ledger;
        this.balance = balance;
    }

    @KafkaListener(topics = Topics.ALLOCATIONS)
    public void onMessage(String json) {
        EventEnvelope event = codec.fromJson(json);
        if (event.type() != EventType.ENERGY_ALLOCATION_PROPOSED) {
            return;
        }
        AllocationProposed a = codec.payload(event, AllocationProposed.class);
        boolean iAmProvider = me.id().equals(a.providerId());
        boolean iAmConsumer = me.id().equals(a.consumerId());
        if (!iAmProvider && !iAmConsumer) {
            return;
        }
        EventGuard.Verdict verdict = guard.check(event);
        if (verdict != EventGuard.Verdict.ACCEPT) {
            log.info("🔁 Proposta {} ignorada: {}", a.allocationId(), verdict);
            return;
        }

        if (iAmProvider) {
            double surplus = balance.current().surplusKwh();
            boolean ok = ledger.reserveOutgoing(a, surplus);
            confirm(a, ok, ok ? "excedente reservado" : "excedente insuficiente (" + surplus + " kWh)");
            log.info(ok ? "📤 Vou enviar {} kWh a {} (ronda {})" : "⛔ Recusei enviar {} kWh a {} (ronda {})",
                    a.kwh(), a.consumerId(), a.roundId());
        } else {
            ledger.recordIncoming(a);
            confirm(a, true, "recebido");
            log.info("📥 Vou receber {} kWh de {} (prioridade {}, ronda {})", a.kwh(), a.providerId(), a.priority(), a.roundId());
        }
    }

    private void confirm(AllocationProposed a, boolean accepted, String reason) {
        publisher.publish(Topics.ALLOCATIONS, EventType.ENERGY_ALLOCATION_CONFIRMED,
                new AllocationConfirmed(a.allocationId(), me.id(), accepted, reason), a.roundId());
    }
}
