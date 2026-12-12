package ao.ucan.energia.coordinator.allocation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Uma RONDA de alocação: fotografia da rede → propostas → (pedido à Central) → resultado.
 * Só é alterada dentro dos métodos synchronized do AllocationCoordinator.
 */
public class AllocationRound {

    public enum Status { WAITING_CENTRAL, COMPLETED }

    private final String roundId;
    private final String reason;
    private final Instant startedAt = Instant.now();
    private final Map<String, AllocationEntry> entries = new LinkedHashMap<>();
    private Status status = Status.COMPLETED;
    private double totalDeficitKwh;
    private double totalSurplusKwh;
    private String centralRequestId;
    private double centralRequestedKwh;
    private Double centralOfferedKwh;
    private List<Demand> pendingForCentral = List.of();
    private List<Demand> unmet = List.of();
    private String note = "";

    public AllocationRound(String roundId, String reason) {
        this.roundId = roundId;
        this.reason = reason;
    }

    public void add(AllocationEntry entry) { entries.put(entry.allocationId(), entry); }
    public AllocationEntry entry(String allocationId) { return entries.get(allocationId); }

    public void waitForCentral(String requestId, double requestedKwh, List<Demand> pending) {
        this.status = Status.WAITING_CENTRAL;
        this.centralRequestId = requestId;
        this.centralRequestedKwh = requestedKwh;
        this.pendingForCentral = List.copyOf(pending);
    }

    public void complete(List<Demand> unmet, String note) {
        this.status = Status.COMPLETED;
        this.unmet = List.copyOf(unmet);
        this.note = note;
    }

    public void setTotals(double surplus, double deficit) { this.totalSurplusKwh = surplus; this.totalDeficitKwh = deficit; }
    public void setCentralOffered(double kwh) { this.centralOfferedKwh = kwh; }

    public String roundId() { return roundId; }
    public Instant startedAt() { return startedAt; }
    public Status status() { return status; }
    public String centralRequestId() { return centralRequestId; }
    public List<Demand> pendingForCentral() { return pendingForCentral; }

    public RoundView view() {
        List<AllocationEntry.AllocationView> allocs = new ArrayList<>();
        entries.values().forEach(e -> allocs.add(e.view()));
        return new RoundView(roundId, reason, startedAt, status, totalSurplusKwh, totalDeficitKwh,
                centralRequestedKwh, centralOfferedKwh, allocs, unmet, AllocationEngine.totalKwh(unmet), note);
    }

    public record RoundView(String roundId, String reason, Instant startedAt, Status status,
                            double totalSurplusKwh, double totalDeficitKwh,
                            double centralRequestedKwh, Double centralOfferedKwh,
                            List<AllocationEntry.AllocationView> allocations,
                            List<Demand> unmet, double unmetKwh, String note) {
    }
}
