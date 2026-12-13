package ao.ucan.energia.coordinator.leader;

import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.events.ParticipantRole;
import ao.ucan.energia.coordinator.participants.ParticipantRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** Eleição de líder e failover entre Coordinators. */
class LeaderElectionTest {

    private static ParticipantIdentity coordinator(String id) {
        return new ParticipantIdentity(id, ParticipantRole.COORDINATOR, id);
    }

    @Test
    void sozinhoEOLider() {
        LeaderElection e = new LeaderElection(new ParticipantRegistry(), coordinator("coordinator-1"), 0);
        e.evaluate();
        assertTrue(e.isLeader());
        assertTrue(e.consumeTakeover());    // assumiu agora → deve fazer uma ronda imediata
        assertFalse(e.consumeTakeover());   // ...mas só uma vez
    }

    @Test
    void comOutroDeMenorIdFicaEmStandby() {
        ParticipantRegistry registry = new ParticipantRegistry();
        registry.recordHeartbeat("coordinator-1", ParticipantRole.COORDINATOR, "c1", Instant.now());
        LeaderElection e = new LeaderElection(registry, coordinator("coordinator-2"), 0);
        e.evaluate();
        assertFalse(e.isLeader());
        assertEquals("coordinator-1", e.view().leaderId());
    }

    @Test
    void failoverQuandoOLiderDeixaDeResponder() {
        ParticipantRegistry registry = new ParticipantRegistry();
        registry.recordHeartbeat("coordinator-1", ParticipantRole.COORDINATOR, "c1", Instant.now().minusSeconds(30));
        LeaderElection standby = new LeaderElection(registry, coordinator("coordinator-2"), 0);
        standby.evaluate();
        assertFalse(standby.isLeader());

        // o FailureDetector marca o líder como indisponível (sem heartbeat há 30 s)
        registry.markUnavailableIfSilentSince("coordinator-1", Instant.now().minusSeconds(6));
        standby.evaluate();

        assertTrue(standby.isLeader());
        assertTrue(standby.consumeTakeover());
    }

    @Test
    void naoSeCandidataDuranteOPeriodoDeEscuta() {
        LeaderElection e = new LeaderElection(new ParticipantRegistry(), coordinator("coordinator-1"), 60_000);
        e.evaluate();
        assertFalse(e.isLeader());
        assertTrue(e.view().listening());
    }

    @Test
    void osNosNaoContamParaAEleicao() {
        ParticipantRegistry registry = new ParticipantRegistry();
        registry.recordHeartbeat("a-node", ParticipantRole.CONSUMER_NODE, "n", Instant.now()); // id "menor" mas não é Coordinator
        LeaderElection e = new LeaderElection(registry, coordinator("coordinator-1"), 0);
        e.evaluate();
        assertTrue(e.isLeader());
    }
}
