package ao.ucan.energia.coordinator.participants;

import ao.ucan.energia.contracts.events.ParticipantRole;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Concorrência no registo de participantes: o listener Kafka (heartbeats) e o FailureDetector
 * mexem no mesmo nó ao mesmo tempo. Cada transição (indisponível/recuperado) deve ser
 * detectada UMA só vez — senão publicaríamos eventos repetidos.
 */
class ParticipantRegistryConcurrencyTest {

    @Test
    void recuperacaoEDetectadaUmaSoVezMesmoComHeartbeatsConcorrentes() throws Exception {
        ParticipantRegistry registry = new ParticipantRegistry();
        registry.recordHeartbeat("node-a", ParticipantRole.CONSUMER_NODE, "A", Instant.now().minusSeconds(60));
        assertTrue(registry.markUnavailableIfSilentSince("node-a", Instant.now()).isPresent());

        AtomicInteger recoveries = new AtomicInteger();
        runConcurrently(32, () -> {
            if (registry.recordHeartbeat("node-a", ParticipantRole.CONSUMER_NODE, "A", Instant.now())) {
                recoveries.incrementAndGet();
            }
        });

        assertEquals(1, recoveries.get());
        assertTrue(registry.isAvailable("node-a"));
    }

    @Test
    void indisponibilidadeEDetectadaUmaSoVez() throws Exception {
        ParticipantRegistry registry = new ParticipantRegistry();
        registry.recordHeartbeat("node-b", ParticipantRole.CONSUMER_NODE, "B", Instant.now().minusSeconds(60));

        AtomicInteger detections = new AtomicInteger();
        runConcurrently(32, () -> {
            if (registry.markUnavailableIfSilentSince("node-b", Instant.now()).isPresent()) {
                detections.incrementAndGet();
            }
        });

        assertEquals(1, detections.get());
        assertFalse(registry.isAvailable("node-b"));
    }

    @Test
    void noComHeartbeatRecenteNaoEMarcadoIndisponivel() {
        ParticipantRegistry registry = new ParticipantRegistry();
        registry.recordHeartbeat("node-c", ParticipantRole.CONSUMER_NODE, "C", Instant.now());
        assertTrue(registry.markUnavailableIfSilentSince("node-c", Instant.now().minusSeconds(6)).isEmpty());
    }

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
