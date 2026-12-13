package ao.ucan.energia.node.network;

import ao.ucan.energia.contracts.payload.AllocationProposed;
import org.junit.jupiter.api.Test;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Um nó com 1 kWh de excedente recebe 100 pedidos de 0,1 kWh AO MESMO TEMPO.
 * Só pode aceitar 10 — nunca prometer mais energia do que tem.
 */
class AllocationLedgerConcurrencyTest {

    @Test
    void nuncaPrometeMaisDoQueOExcedente() throws Exception {
        AllocationLedger ledger = new AllocationLedger();
        AtomicInteger accepted = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        for (int i = 0; i < 100; i++) {
            AllocationProposed a = new AllocationProposed("a" + i, "R1", "node-a", "node-x", 0.1, 3);
            pool.submit(() -> {
                start.await();
                if (ledger.reserveOutgoing(a, 1.0)) {
                    accepted.incrementAndGet();
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(10, accepted.get());
        assertEquals(1.0, ledger.view().sentKwh(), 1e-6);
    }

    @Test
    void novaRondaSubstituiAAnterior() {
        AllocationLedger ledger = new AllocationLedger();
        ledger.recordIncoming(new AllocationProposed("x", "R1", "node-b", "node-a", 2.0, 1));
        ledger.recordIncoming(new AllocationProposed("y", "R2", "node-c", "node-a", 0.5, 1));
        assertEquals("R2", ledger.view().roundId());
        assertEquals(0.5, ledger.view().receivedKwh(), 1e-6);
    }
}
