package ao.ucan.energia.contracts.kafka;

import ao.ucan.energia.contracts.events.EventEnvelope;
import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantRole;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Testes do tratamento de mensagens DUPLICADAS e ATRASADAS (inclui concorrência). */
class EventGuardTest {

    @Test
    void mensagemDuplicadaEIgnorada() {
        EventGuard guard = new EventGuard();
        EventEnvelope e = event("node-a", EventType.NODE_HEARTBEAT, 10);
        assertEquals(EventGuard.Verdict.ACCEPT, guard.check(e));
        assertEquals(EventGuard.Verdict.DUPLICATE, guard.check(e));   // o Kafka entregou 2 vezes
    }

    @Test
    void mensagemAtrasadaEIgnorada() {
        EventGuard guard = new EventGuard();
        assertEquals(EventGuard.Verdict.ACCEPT, guard.check(event("node-a", EventType.ENERGY_SURPLUS_DETECTED, 20)));
        // chega depois uma mensagem MAIS ANTIGA (sequência 15) do mesmo nó e tipo
        assertEquals(EventGuard.Verdict.STALE, guard.check(event("node-a", EventType.ENERGY_SURPLUS_DETECTED, 15)));
    }

    @Test
    void sequenciasSaoIndependentesPorNoEPorTipo() {
        EventGuard guard = new EventGuard();
        assertEquals(EventGuard.Verdict.ACCEPT, guard.check(event("node-a", EventType.ENERGY_SURPLUS_DETECTED, 20)));
        assertEquals(EventGuard.Verdict.ACCEPT, guard.check(event("node-b", EventType.ENERGY_SURPLUS_DETECTED, 5)));
        assertEquals(EventGuard.Verdict.ACCEPT, guard.check(event("node-a", EventType.NODE_HEARTBEAT, 5)));
    }

    @Test
    void mesmaMensagemEmVariasThreadsSoEAceiteUmaVez() throws Exception {
        EventGuard guard = new EventGuard();
        EventEnvelope e = event("node-a", EventType.ENERGY_DEFICIT_DETECTED, 100);
        int threads = 16;
        AtomicInteger accepted = new AtomicInteger();
        runConcurrently(threads, () -> {
            if (guard.check(e) == EventGuard.Verdict.ACCEPT) {
                accepted.incrementAndGet();
            }
        });
        assertEquals(1, accepted.get());
    }

    @Test
    void eventosConcorrentesNuncaFazemASequenciaRecuar() throws Exception {
        EventGuard guard = new EventGuard();
        int threads = 8, perThread = 500;
        ConcurrentLinkedQueue<Long> acceptedSeqs = new ConcurrentLinkedQueue<>();
        AtomicInteger next = new AtomicInteger();
        runConcurrently(threads, () -> {
            for (int i = 0; i < perThread; i++) {
                long seq = next.incrementAndGet();
                if (guard.check(event("node-a", EventType.ENERGY_STORAGE_UPDATED, seq)) == EventGuard.Verdict.ACCEPT) {
                    acceptedSeqs.add(seq);
                }
            }
        });
        // a última sequência (a maior) tem de ter sido aceite, e nada depois dela
        long max = threads * perThread;
        assertTrue(acceptedSeqs.contains(max), "a sequência mais recente tem de ser aceite");
        assertEquals(EventGuard.Verdict.STALE, guard.check(event("node-a", EventType.ENERGY_STORAGE_UPDATED, max - 1)));
    }

    // ------------------------------------------------------------------

    static EventEnvelope event(String source, EventType type, long seq) {
        return new EventEnvelope(UUID.randomUUID(), type, source, ParticipantRole.CONSUMER_NODE, seq,
                Instant.now(), null, null);
    }

    /** Arranca N threads ao MESMO tempo (CountDownLatch) para maximizar a concorrência. */
    static void runConcurrently(int threads, Runnable task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            CompletableFuture<?>[] all = new CompletableFuture<?>[threads];
            for (int i = 0; i < threads; i++) {
                all[i] = CompletableFuture.runAsync(() -> {
                    try {
                        start.await();
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    task.run();
                }, pool);
            }
            start.countDown();
            CompletableFuture.allOf(all).get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }
}
