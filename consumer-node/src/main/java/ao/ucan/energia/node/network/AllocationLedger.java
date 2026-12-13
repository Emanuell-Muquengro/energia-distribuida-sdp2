package ao.ucan.energia.node.network;

import ao.ucan.energia.contracts.payload.AllocationProposed;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * "Livro" das alocações da ronda actual deste nó: o que vai receber e o que vai enviar.
 * Cada ronda nova substitui a anterior (a alocação é sempre para o intervalo actual).
 *
 * SAGA (compensação): uma alocação envolve DOIS participantes. Se um deles recusar depois
 * de o outro já ter aceite, o que aceitou tem de DESFAZER a sua parte → compensate(...).
 *
 * synchronized: o listener Kafka escreve e a API REST lê, em threads diferentes.
 */
@Component
public class AllocationLedger {

    private static final double EPS = 1e-6;
    private static final int MAX_CANCELLED = 1000;

    private String roundId;
    private final List<AllocationProposed> incoming = new ArrayList<>();
    private final List<AllocationProposed> outgoing = new ArrayList<>();
    private double committedOutgoingKwh;
    private final List<String> compensations = new ArrayList<>();

    /**
     * Alocações já canceladas. Guardamos os ids porque a recusa do outro participante
     * pode chegar ANTES da própria proposta: vêm de emissores diferentes, logo de partições
     * diferentes, e o Kafka só garante ordem DENTRO de uma partição.
     */
    private final Set<String> cancelled = new LinkedHashSet<>();

    /**
     * Pedido para ENVIAR energia. Só aceitamos se ainda tivermos excedente suficiente
     * (o nosso estado pode ter mudado desde que o Coordinator fez a fotografia da rede!).
     */
    public synchronized boolean reserveOutgoing(AllocationProposed a, double currentSurplusKwh) {
        switchRoundIfNeeded(a.roundId());
        if (cancelled.contains(a.allocationId()) || committedOutgoingKwh + a.kwh() > currentSurplusKwh + EPS) {
            return false;
        }
        committedOutgoingKwh += a.kwh();
        outgoing.add(a);
        return true;
    }

    /** @return false se a alocação já tinha sido cancelada (a recusa chegou primeiro). */
    public synchronized boolean recordIncoming(AllocationProposed a) {
        switchRoundIfNeeded(a.roundId());
        if (cancelled.contains(a.allocationId())) {
            return false;
        }
        incoming.add(a);
        return true;
    }

    /**
     * COMPENSAÇÃO: outro participante recusou a alocação → desfazemos a nossa parte.
     * @return descrição do que foi desfeito, ou vazio se a alocação não era nossa / ainda não chegou.
     */
    public synchronized Optional<String> compensate(String allocationId, String rejectedBy) {
        cancelled.add(allocationId);
        if (cancelled.size() > MAX_CANCELLED) {
            Iterator<String> it = cancelled.iterator();
            it.next();
            it.remove();
        }
        for (Iterator<AllocationProposed> it = incoming.iterator(); it.hasNext(); ) {
            AllocationProposed a = it.next();
            if (a.allocationId().equals(allocationId)) {
                it.remove();
                return Optional.of(record("cancelada a recepção de " + a.kwh() + " kWh de " + a.providerId()
                        + " (" + rejectedBy + " recusou)"));
            }
        }
        for (Iterator<AllocationProposed> it = outgoing.iterator(); it.hasNext(); ) {
            AllocationProposed a = it.next();
            if (a.allocationId().equals(allocationId)) {
                it.remove();
                committedOutgoingKwh -= a.kwh();
                return Optional.of(record("libertados " + a.kwh() + " kWh reservados para " + a.consumerId()
                        + " (" + rejectedBy + " recusou)"));
            }
        }
        return Optional.empty();
    }

    public synchronized LedgerView view() {
        double received = incoming.stream().mapToDouble(AllocationProposed::kwh).sum();
        return new LedgerView(roundId, List.copyOf(incoming), List.copyOf(outgoing),
                Math.round(received * 1000) / 1000.0, Math.round(committedOutgoingKwh * 1000) / 1000.0,
                List.copyOf(compensations));
    }

    private String record(String text) {
        compensations.add(text);
        return text;
    }

    private void switchRoundIfNeeded(String newRoundId) {
        if (!newRoundId.equals(roundId)) {
            roundId = newRoundId;
            incoming.clear();
            outgoing.clear();
            compensations.clear();
            committedOutgoingKwh = 0;
        }
    }

    public record LedgerView(String roundId, List<AllocationProposed> incoming, List<AllocationProposed> outgoing,
                             double receivedKwh, double sentKwh, List<String> compensations) {
    }
}
