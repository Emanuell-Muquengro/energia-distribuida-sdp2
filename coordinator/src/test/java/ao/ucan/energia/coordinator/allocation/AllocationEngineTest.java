package ao.ucan.energia.coordinator.allocation;

import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.payload.PriorityDemand;
import ao.ucan.energia.coordinator.network.NodeEnergyState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes do algoritmo de alocação com o exemplo da secção 9 do enunciado:
 *   Residência A +5 kWh, Residência B −3 kWh, Escola +4 kWh, Centro de saúde −3 kWh
 *   → 9 kWh de excedente, 6 kWh de défice.
 */
class AllocationEngineTest {

    private static final double EPS = 1e-6;
    private final AllocationEngine engine = new AllocationEngine();

    @Test
    void exemploDoEnunciadoCobreTodosOsDefices() {
        List<NodeEnergyState> nodes = List.of(
                excedente("residencia-a", 5),
                defice("residencia-b", new PriorityDemand(3, 3)),
                excedente("escola", 4),
                defice("centro-saude", new PriorityDemand(1, 3)));

        PeerPlan plan = engine.planPeerToPeer(nodes);

        assertTrue(plan.remaining().isEmpty(), "não deve ficar défice por cobrir");
        assertEquals(6.0, plan.allocations().stream().mapToDouble(PlannedAllocation::kwh).sum(), EPS);
        // o centro de saúde (prioridade 1) é servido PRIMEIRO, pelo maior fornecedor (residencia-a)
        PlannedAllocation first = plan.allocations().get(0);
        assertEquals("centro-saude", first.consumerId());
        assertEquals("residencia-a", first.providerId());
    }

    @Test
    void semExcedenteSuficienteSobraParaACentral() {
        List<NodeEnergyState> nodes = List.of(
                excedente("a", 1),
                defice("b", new PriorityDemand(2, 2), new PriorityDemand(5, 1)));

        PeerPlan plan = engine.planPeerToPeer(nodes);

        assertEquals(List.of(new Demand("b", 2, 1.0), new Demand("b", 5, 1.0)), plan.remaining());
    }

    @Test
    void insuficienciaCortaPrimeiroAsPrioridadesMaisBaixas() {
        List<Demand> remaining = List.of(new Demand("b", 1, 2), new Demand("c", 3, 2), new Demand("d", 5, 2));

        CentralPlan cp = engine.allocateFromCentral("central", remaining, 3.0);

        assertEquals(3.0, cp.allocations().stream().mapToDouble(PlannedAllocation::kwh).sum(), EPS);
        // prioridade 1 totalmente servida, prioridade 3 metade, prioridade 5 nada
        assertEquals(List.of(new Demand("c", 3, 1.0), new Demand("d", 5, 2.0)), cp.unmet());
    }

    @Test
    void umNoNuncaFornecaASiProprio() {
        NodeEnergyState estranho = new NodeEnergyState("x", ParticipantRole.CONSUMER_NODE, 0, 0, 0, 0,
                2, 1, List.of(new PriorityDemand(1, 1)), java.time.Instant.now());
        PeerPlan plan = engine.planPeerToPeer(List.of(estranho));
        assertTrue(plan.allocations().isEmpty());
        assertEquals(1, plan.remaining().size());
    }

    private static NodeEnergyState excedente(String id, double kwh) {
        return NodeEnergyState.empty(id, ParticipantRole.CONSUMER_NODE).withBalance(kwh, 0, List.of());
    }

    private static NodeEnergyState defice(String id, PriorityDemand... unmet) {
        double total = 0;
        for (PriorityDemand d : unmet) {
            total += d.kwh();
        }
        return NodeEnergyState.empty(id, ParticipantRole.CONSUMER_NODE).withBalance(0, total, List.of(unmet));
    }
}
