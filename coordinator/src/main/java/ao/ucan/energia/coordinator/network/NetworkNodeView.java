package ao.ucan.energia.coordinator.network;

import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.payload.PriorityDemand;

import java.time.Instant;
import java.util.List;

/** Vista combinada (disponibilidade + estado energético) para a API e o dashboard. */
public record NetworkNodeView(
        String id, String name, ParticipantRole role, String url, boolean available, Instant lastSeen,
        double producedKwh, double consumedKwh, double storedKwh, double storageCapacityKwh,
        double surplusKwh, double deficitKwh, List<PriorityDemand> unmetByPriority
) {
}
