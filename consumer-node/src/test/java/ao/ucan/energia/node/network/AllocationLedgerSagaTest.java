package ao.ucan.energia.node.network;

import ao.ucan.energia.contracts.payload.AllocationProposed;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Saga coreografada: quando um participante recusa uma alocação que o outro já aceitou,
 * quem aceitou desfaz a sua parte (compensação).
 */
class AllocationLedgerSagaTest {

    @Test
    void consumidorDesfazRecepcaoQuandoFornecedorRecusa() {
        AllocationLedger ledger = new AllocationLedger();
        ledger.recordIncoming(new AllocationProposed("al-1", "R1", "node-a", "node-b", 3.0, 3));
        assertEquals(3.0, ledger.view().receivedKwh(), 1e-6);

        assertTrue(ledger.compensate("al-1", "node-a").isPresent());

        assertEquals(0.0, ledger.view().receivedKwh(), 1e-6);
        assertEquals(1, ledger.view().compensations().size());
    }

    @Test
    void fornecedorLibertaReservaQuandoConsumidorRecusa() {
        AllocationLedger ledger = new AllocationLedger();
        AllocationProposed a = new AllocationProposed("al-2", "R1", "node-a", "node-b", 1.0, 2);
        assertTrue(ledger.reserveOutgoing(a, 1.0));
        // sem a compensação, este segundo pedido seria recusado (excedente todo reservado)
        assertFalse(ledger.reserveOutgoing(new AllocationProposed("al-3", "R1", "node-a", "node-c", 1.0, 2), 1.0));

        ledger.compensate("al-2", "node-b");

        assertEquals(0.0, ledger.view().sentKwh(), 1e-6);
        assertTrue(ledger.reserveOutgoing(new AllocationProposed("al-4", "R1", "node-a", "node-c", 1.0, 2), 1.0));
    }

    @Test
    void recusaQueChegaAntesDaPropostaTambemEHonrada() {
        // A recusa vem do fornecedor (outra partição) e pode chegar ANTES da proposta do Coordinator
        AllocationLedger ledger = new AllocationLedger();
        assertTrue(ledger.compensate("al-5", "node-a").isEmpty());   // ainda não conhecíamos a alocação

        boolean recorded = ledger.recordIncoming(new AllocationProposed("al-5", "R1", "node-a", "node-b", 2.0, 1));

        assertFalse(recorded);
        assertEquals(0.0, ledger.view().receivedKwh(), 1e-6);
    }
}
