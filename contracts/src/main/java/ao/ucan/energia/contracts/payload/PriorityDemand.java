package ao.ucan.energia.contracts.payload;

/**
 * Energia necessária para uma prioridade.
 * Convenção: prioridade 1 = mais importante (ex.: hospital, frigorífico) ... 5 = menos importante.
 */
public record PriorityDemand(int priority, double kwh) {
}
