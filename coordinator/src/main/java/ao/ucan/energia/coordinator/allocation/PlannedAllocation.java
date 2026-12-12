package ao.ucan.energia.coordinator.allocation;

/** "provider envia kwh ao consumer" — ainda por confirmar pelos participantes. */
public record PlannedAllocation(String providerId, String consumerId, double kwh, int priority) {
}
