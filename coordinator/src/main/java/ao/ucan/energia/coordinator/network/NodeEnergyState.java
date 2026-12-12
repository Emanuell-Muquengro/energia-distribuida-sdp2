package ao.ucan.energia.coordinator.network;

import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.payload.PriorityDemand;

import java.time.Instant;
import java.util.List;

/**
 * O que o Coordinator sabe sobre o estado energético de um participante.
 * Imutável: cada evento recebido produz uma NOVA versão (métodos with...).
 */
public record NodeEnergyState(
        String id,
        ParticipantRole role,
        double producedKwh,
        double consumedKwh,
        double storedKwh,
        double storageCapacityKwh,
        double surplusKwh,
        double deficitKwh,
        List<PriorityDemand> unmetByPriority,
        Instant updatedAt
) {
    public static NodeEnergyState empty(String id, ParticipantRole role) {
        return new NodeEnergyState(id, role, 0, 0, 0, 0, 0, 0, List.of(), Instant.now());
    }

    public NodeEnergyState withProduction(double produced) {
        return new NodeEnergyState(id, role, produced, consumedKwh, storedKwh, storageCapacityKwh,
                surplusKwh, deficitKwh, unmetByPriority, Instant.now());
    }

    public NodeEnergyState withConsumption(double consumed) {
        return new NodeEnergyState(id, role, producedKwh, consumed, storedKwh, storageCapacityKwh,
                surplusKwh, deficitKwh, unmetByPriority, Instant.now());
    }

    public NodeEnergyState withStorage(double stored, double capacity) {
        return new NodeEnergyState(id, role, producedKwh, consumedKwh, stored, capacity,
                surplusKwh, deficitKwh, unmetByPriority, Instant.now());
    }

    public NodeEnergyState withBalance(double surplus, double deficit, List<PriorityDemand> unmet) {
        return new NodeEnergyState(id, role, producedKwh, consumedKwh, storedKwh, storageCapacityKwh,
                surplus, deficit, List.copyOf(unmet), Instant.now());
    }

    /** O balanço (o que interessa à alocação) mudou em relação a outra versão? */
    public boolean balanceDiffers(NodeEnergyState other) {
        return Double.compare(surplusKwh, other.surplusKwh) != 0
                || Double.compare(deficitKwh, other.deficitKwh) != 0
                || !unmetByPriority.equals(other.unmetByPriority);
    }
}
