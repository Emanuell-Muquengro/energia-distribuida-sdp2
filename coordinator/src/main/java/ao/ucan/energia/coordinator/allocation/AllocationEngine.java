package ao.ucan.energia.coordinator.allocation;

import ao.ucan.energia.contracts.payload.PriorityDemand;
import ao.ucan.energia.coordinator.network.NodeEnergyState;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * ALGORITMO DE ALOCAÇÃO (função pura → testável, ver AllocationEngineTest).
 *
 * Fase 1 — aproveitamento de excedentes entre nós:
 *   1. Junta todas as necessidades (défices) de todos os nós, separadas por prioridade.
 *   2. Ordena por PRIORIDADE (1 primeiro). Empate → id do nó (resultado determinístico).
 *   3. Para cada necessidade, vai buscar energia aos fornecedores com MAIS excedente primeiro
 *      (algoritmo guloso — "greedy"). Um nó nunca fornece a si próprio.
 *   4. O que não for coberto fica em "remaining".
 *
 * Fase 2 — reserva central:
 *   5. A Central oferece X kWh; distribui-se pela mesma ordem de prioridade.
 *   6. O que mesmo assim ficar por cobrir é INSUFICIÊNCIA: como servimos por prioridade,
 *      são sempre as prioridades MENOS importantes que ficam sem energia.
 */
@Component
public class AllocationEngine {

    private static final double EPS = 1e-9;

    public PeerPlan planPeerToPeer(List<NodeEnergyState> nodes) {
        List<Demand> demands = new ArrayList<>();
        for (NodeEnergyState n : nodes) {
            for (PriorityDemand pd : n.unmetByPriority()) {
                if (pd.kwh() > EPS) {
                    demands.add(new Demand(n.id(), pd.priority(), pd.kwh()));
                }
            }
        }
        demands.sort(Comparator.comparingInt(Demand::priority).thenComparing(Demand::nodeId));

        // Fornecedores: excedente disponível de cada nó (mapa mutável, vai diminuindo)
        Map<String, Double> supply = new LinkedHashMap<>();
        nodes.stream()
                .filter(n -> n.surplusKwh() > EPS)
                .sorted(Comparator.comparingDouble(NodeEnergyState::surplusKwh).reversed()
                        .thenComparing(NodeEnergyState::id))
                .forEach(n -> supply.put(n.id(), n.surplusKwh()));

        List<PlannedAllocation> allocations = new ArrayList<>();
        List<Demand> remaining = new ArrayList<>();
        for (Demand d : demands) {
            double need = d.kwh();
            for (Map.Entry<String, Double> provider : supply.entrySet()) {
                if (need <= EPS) {
                    break;
                }
                if (provider.getKey().equals(d.nodeId()) || provider.getValue() <= EPS) {
                    continue;
                }
                double give = Math.min(need, provider.getValue());
                provider.setValue(provider.getValue() - give);
                need -= give;
                allocations.add(new PlannedAllocation(provider.getKey(), d.nodeId(), round(give), d.priority()));
            }
            if (need > EPS) {
                remaining.add(new Demand(d.nodeId(), d.priority(), round(need)));
            }
        }
        return new PeerPlan(allocations, remaining);
    }

    public CentralPlan allocateFromCentral(String centralId, List<Demand> remaining, double offeredKwh) {
        double available = offeredKwh;
        List<PlannedAllocation> allocations = new ArrayList<>();
        List<Demand> unmet = new ArrayList<>();
        for (Demand d : remaining) {             // já vem ordenado por prioridade
            double give = Math.min(d.kwh(), Math.max(0, available));
            if (give > EPS) {
                allocations.add(new PlannedAllocation(centralId, d.nodeId(), round(give), d.priority()));
                available -= give;
            }
            if (d.kwh() - give > EPS) {
                unmet.add(new Demand(d.nodeId(), d.priority(), round(d.kwh() - give)));
            }
        }
        return new CentralPlan(allocations, unmet);
    }

    public static double totalKwh(List<Demand> demands) {
        return round(demands.stream().mapToDouble(Demand::kwh).sum());
    }

    static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
