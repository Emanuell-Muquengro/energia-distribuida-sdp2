package ao.ucan.energia.coordinator.network;

import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.payload.PriorityDemand;
import ao.ucan.energia.coordinator.participants.ParticipantRegistry;
import ao.ucan.energia.coordinator.participants.ParticipantStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

/** GET /api/network — estado de todos os participantes (usado pelo dashboard). */
@RestController
@RequestMapping("/api/network")
public class NetworkController {

    private final ParticipantRegistry registry;
    private final NetworkState network;

    public NetworkController(ParticipantRegistry registry, NetworkState network) {
        this.registry = registry;
        this.network = network;
    }

    @GetMapping
    public List<NetworkNodeView> list() {
        return registry.all().stream()
                .sorted(Comparator.comparing((ParticipantStatus p) -> p.role()).thenComparing(ParticipantStatus::id))
                .map(p -> {
                    NodeEnergyState s = network.get(p.id()).orElse(NodeEnergyState.empty(p.id(), p.role()));
                    List<PriorityDemand> unmet = s.unmetByPriority();
                    return new NetworkNodeView(p.id(), p.name(), p.role(), p.url(), p.available(), p.lastSeen(),
                            s.producedKwh(), s.consumedKwh(), s.storedKwh(), s.storageCapacityKwh(),
                            s.surplusKwh(), s.deficitKwh(), unmet);
                })
                .filter(v -> v.role() != ParticipantRole.COORDINATOR)
                .toList();
    }
}
