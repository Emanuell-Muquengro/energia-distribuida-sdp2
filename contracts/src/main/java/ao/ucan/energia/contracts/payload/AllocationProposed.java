package ao.ucan.energia.contracts.payload;

/** ENERGY_ALLOCATION_PROPOSED — o Coordinator propõe: "provider envia kwh ao consumer". */
public record AllocationProposed(String allocationId, String roundId, String providerId,
                                 String consumerId, double kwh, int priority) {
}
