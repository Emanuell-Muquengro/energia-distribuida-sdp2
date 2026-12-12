package ao.ucan.energia.contracts.payload;

import java.util.List;

/** ENERGY_DEFICIT_DETECTED — energia em falta, por prioridade. */
public record DeficitDetected(double deficitKwh, List<PriorityDemand> unmetByPriority) {
}
