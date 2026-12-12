package ao.ucan.energia.contracts.payload;

/** ENERGY_ALLOCATION_CONFIRMED — um participante aceita (ou recusa) uma alocação. */
public record AllocationConfirmed(String allocationId, String participantId, boolean accepted, String reason) {
}
