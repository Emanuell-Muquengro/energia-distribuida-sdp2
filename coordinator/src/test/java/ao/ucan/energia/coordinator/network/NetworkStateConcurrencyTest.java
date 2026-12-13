package ao.ucan.energia.coordinator.network;

import ao.ucan.energia.coordinator.participants.ParticipantRegistry;
import org.junit.jupiter.api.Test;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Uma mudança na rede deve originar UMA ronda de alocação, não várias em paralelo. */
class NetworkStateConcurrencyTest {

    @Test
    void cadaMudancaEConsumidaPorUmaSoRonda() throws Exception {
        NetworkState network = new NetworkState(new ParticipantRegistry());
        network.markDirty("teste");

        AtomicInteger rounds = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        for (int i = 0; i < 16; i++) {
            pool.submit(() -> {
                start.await();
                network.consumeDirty().ifPresent(r -> rounds.incrementAndGet());
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(1, rounds.get());
        assertTrue(network.consumeDirty().isEmpty());
    }
}
