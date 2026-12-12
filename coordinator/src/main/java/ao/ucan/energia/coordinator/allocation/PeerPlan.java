package ao.ucan.energia.coordinator.allocation;

import java.util.List;

/** Resultado da fase 1 (entre Consumer Nodes): alocações + o que ficou por cobrir. */
public record PeerPlan(List<PlannedAllocation> allocations, List<Demand> remaining) {
}
