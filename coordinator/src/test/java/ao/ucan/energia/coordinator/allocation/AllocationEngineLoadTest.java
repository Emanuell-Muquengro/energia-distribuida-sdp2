package ao.ucan.energia.coordinator.allocation;

import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.contracts.payload.PriorityDemand;
import ao.ucan.energia.coordinator.network.NodeEnergyState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Teste de CARGA do algoritmo: uma comunidade com 2 000 nós (metade com excedente, metade com défice).
 * Verifica (1) que termina depressa e (2) que a energia é conservada: nada é criado nem perdido.
 */
class AllocationEngineLoadTest {

    @Test
    void doisMilNosSaoAlocadosRapidamenteEComConservacaoDeEnergia() {
        Random random = new Random(42);                  // semente fixa → teste reprodutível
        List<NodeEnergyState> nodes = new ArrayList<>();
        double totalSurplus = 0, totalDeficit = 0;
        for (int i = 0; i < 2000; i++) {
            NodeEnergyState n = NodeEnergyState.empty(String.format("node-%04d", i), ParticipantRole.CONSUMER_NODE);
            double kwh = Math.round(random.nextDouble() * 5 * 1000) / 1000.0 + 0.001;
            if (i % 2 == 0) {
                n = n.withBalance(kwh, 0, List.of());
                totalSurplus += kwh;
            } else {
                n = n.withBalance(0, kwh, List.of(new PriorityDemand(1 + random.nextInt(5), kwh)));
                totalDeficit += kwh;
            }
            nodes.add(n);
        }

        AllocationEngine engine = new AllocationEngine();
        long t0 = System.nanoTime();
        PeerPlan plan = engine.planPeerToPeer(nodes);
        long ms = (System.nanoTime() - t0) / 1_000_000;

        double allocated = plan.allocations().stream().mapToDouble(PlannedAllocation::kwh).sum();
        double remaining = plan.remaining().stream().mapToDouble(Demand::kwh).sum();

        System.out.printf("Carga: 2000 nós, %d alocações em %d ms%n", plan.allocations().size(), ms);
        assertTrue(ms < 2000, "a ronda deve demorar menos de 2 s (demorou " + ms + " ms)");
        // conservação: o que foi alocado + o que falta = défice total (tolerância de arredondamento)
        assertEquals(totalDeficit, allocated + remaining, 0.01 * 2000);
        assertTrue(allocated <= totalSurplus + 1e-6, "nunca se aloca mais do que o excedente existente");
    }
}
