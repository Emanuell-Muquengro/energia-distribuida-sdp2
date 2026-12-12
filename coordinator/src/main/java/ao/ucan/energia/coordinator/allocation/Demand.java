package ao.ucan.energia.coordinator.allocation;

/** Uma necessidade de energia: o nó X precisa de Y kWh com prioridade P. */
public record Demand(String nodeId, int priority, double kwh) {
}
