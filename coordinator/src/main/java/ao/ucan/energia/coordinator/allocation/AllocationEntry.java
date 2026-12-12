package ao.ucan.energia.coordinator.allocation;

/**
 * Uma alocação proposta e o seu estado de confirmação.
 * Precisa de DUAS confirmações: do fornecedor e do consumidor.
 * Mutável, mas só é alterada dentro dos métodos synchronized do AllocationCoordinator.
 */
public class AllocationEntry {

    public enum Status { PROPOSED, CONFIRMED, REJECTED }

    private final String allocationId;
    private final PlannedAllocation plan;
    private Boolean providerAccepted;   // null = ainda sem resposta
    private Boolean consumerAccepted;
    private String reason;

    public AllocationEntry(String allocationId, PlannedAllocation plan) {
        this.allocationId = allocationId;
        this.plan = plan;
    }

    public void confirm(String participantId, boolean accepted, String reason) {
        if (participantId.equals(plan.providerId())) {
            providerAccepted = accepted;
        }
        if (participantId.equals(plan.consumerId())) {
            consumerAccepted = accepted;
        }
        if (!accepted) {
            this.reason = participantId + ": " + reason;
        }
    }

    public Status status() {
        if (Boolean.FALSE.equals(providerAccepted) || Boolean.FALSE.equals(consumerAccepted)) {
            return Status.REJECTED;
        }
        if (Boolean.TRUE.equals(providerAccepted) && Boolean.TRUE.equals(consumerAccepted)) {
            return Status.CONFIRMED;
        }
        return Status.PROPOSED;
    }

    public String allocationId() { return allocationId; }
    public PlannedAllocation plan() { return plan; }

    public AllocationView view() {
        return new AllocationView(allocationId, plan.providerId(), plan.consumerId(), plan.kwh(),
                plan.priority(), status(), reason);
    }

    public record AllocationView(String allocationId, String providerId, String consumerId, double kwh,
                                 int priority, Status status, String reason) {
    }
}
