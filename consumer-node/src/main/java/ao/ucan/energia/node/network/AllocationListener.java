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
 * Participação do nó nas alocações (tópico energy.allocations):
 *  - ENERGY_ALLOCATION_PROPOSED  → aceita ou recusa e responde com ENERGY_ALLOCATION_CONFIRMED
 *  - ENERGY_ALLOCATION_CONFIRMED de OUTRO participante com accepted=false → COMPENSAÇÃO (Saga)
 *
 * Saga coreografada: não há um orquestrador a mandar desfazer; cada participante
 * observa os eventos dos outros e desfaz a sua parte quando a operação conjunta falha.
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
        if (event.type() == EventType.ENERGY_ALLOCATION_PROPOSED) {
            onProposal(event);
        } else if (event.type() == EventType.ENERGY_ALLOCATION_CONFIRMED) {
            onConfirmation(event);
        }
    }

    private void onProposal(EventEnvelope event) {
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
            boolean ok = ledger.recordIncoming(a);
            confirm(a, ok, ok ? "recebido" : "alocação já cancelada pelo fornecedor");
            if (ok) {
                log.info("📥 Vou receber {} kWh de {} (prioridade {}, ronda {})", a.kwh(), a.providerId(), a.priority(), a.roundId());
            } else {
                log.info("↩️ Proposta {} chegou depois da recusa do fornecedor — ignorada", a.allocationId());
            }
        }
    }

    /** SAGA: o outro participante recusou → desfazemos a nossa parte da alocação. */
    private void onConfirmation(EventEnvelope event) {
        AllocationConfirmed c = codec.payload(event, AllocationConfirmed.class);
        if (c.accepted() || me.id().equals(c.participantId())) {
            return;
        }
        if (guard.check(event) != EventGuard.Verdict.ACCEPT) {
            return;
        }
        ledger.compensate(c.allocationId(), c.participantId())
                .ifPresent(what -> log.warn("↩️ COMPENSAÇÃO (Saga): {}", what));
    }

    private void confirm(AllocationProposed a, boolean accepted, String reason) {
        publisher.publish(Topics.ALLOCATIONS, EventType.ENERGY_ALLOCATION_CONFIRMED,
                new AllocationConfirmed(a.allocationId(), me.id(), accepted, reason), a.roundId());
    }
}
