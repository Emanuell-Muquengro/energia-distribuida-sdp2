package ao.ucan.energia.coordinator.allocation;

import java.util.List;

/** Resultado da fase 2 (Central): alocações da central + o que fica SEM energia (insuficiência). */
public record CentralPlan(List<PlannedAllocation> allocations, List<Demand> unmet) {
}
