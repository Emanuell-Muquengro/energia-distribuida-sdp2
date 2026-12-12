package ao.ucan.energia.node.network;

import ao.ucan.energia.contracts.payload.AllocationProposed;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * "Livro" das alocações da ronda actual deste nó: o que vai receber e o que vai enviar.
 * Cada ronda nova substitui a anterior (a alocação é sempre para o intervalo actual).
 *
 * synchronized: o listener Kafka escreve e a API REST lê, em threads diferentes.
 */
@Component
public class AllocationLedger {

    private static final double EPS = 1e-6;

    private String roundId;
    private final List<AllocationProposed> incoming = new ArrayList<>();
    private final List<AllocationProposed> outgoing = new ArrayList<>();
    private double committedOutgoingKwh;

    /**
     * Pedido para ENVIAR energia. Só aceitamos se ainda tivermos excedente suficiente
     * (o nosso estado pode ter mudado desde que o Coordinator fez a fotografia da rede!).
     */
    public synchronized boolean reserveOutgoing(AllocationProposed a, double currentSurplusKwh) {
        switchRoundIfNeeded(a.roundId());
        if (committedOutgoingKwh + a.kwh() > currentSurplusKwh + EPS) {
            return false;
        }
        committedOutgoingKwh += a.kwh();
        outgoing.add(a);
        return true;
    }

    public synchronized void recordIncoming(AllocationProposed a) {
        switchRoundIfNeeded(a.roundId());
        incoming.add(a);
    }

    public synchronized LedgerView view() {
        double received = incoming.stream().mapToDouble(AllocationProposed::kwh).sum();
        return new LedgerView(roundId, List.copyOf(incoming), List.copyOf(outgoing),
                Math.round(received * 1000) / 1000.0, Math.round(committedOutgoingKwh * 1000) / 1000.0);
    }

    private void switchRoundIfNeeded(String newRoundId) {
        if (!newRoundId.equals(roundId)) {
            roundId = newRoundId;
            incoming.clear();
            outgoing.clear();
            committedOutgoingKwh = 0;
        }
    }

    public record LedgerView(String roundId, List<AllocationProposed> incoming, List<AllocationProposed> outgoing,
                             double receivedKwh, double sentKwh) {
    }
}
