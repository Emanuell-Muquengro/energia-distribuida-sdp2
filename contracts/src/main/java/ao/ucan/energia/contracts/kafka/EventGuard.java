package ao.ucan.energia.contracts.kafka;

import ao.ucan.energia.contracts.events.EventEnvelope;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * "Porteiro" dos eventos recebidos. Antes de processar um evento, pergunta-se:
 *   1) Já processei esta mensagem? (DUPLICADO — o Kafka garante "pelo menos uma vez",
 *      por isso a mesma mensagem pode chegar 2 vezes)
 *   2) Já processei algo MAIS RECENTE do mesmo emissor e do mesmo tipo? (ATRASADO / fora de ordem)
 * Se qualquer resposta for "sim", o evento é ignorado.
 */
@Component
public class EventGuard {

    private static final int MAX_REMEMBERED_IDS = 10_000;

    /** Últimos eventIds vistos (memória limitada: os mais antigos são esquecidos). */
    private final Map<UUID, Boolean> seenIds = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
            return size() > MAX_REMEMBERED_IDS;
        }
    };

    /** Última sequência processada por (emissor + tipo de evento). */
    private final ConcurrentHashMap<String, Long> lastSequence = new ConcurrentHashMap<>();

    public enum Verdict { ACCEPT, DUPLICATE, STALE }

    public Verdict check(EventEnvelope event) {
        // 1) Duplicado? (synchronized porque LinkedHashMap não é thread-safe)
        synchronized (seenIds) {
            if (seenIds.putIfAbsent(event.eventId(), Boolean.TRUE) != null) {
                return Verdict.DUPLICATE;
            }
        }
        // 2) Atrasado? Actualização atómica: só avança se a sequência for maior.
        String key = event.sourceId() + "|" + event.type();
        long[] previous = new long[1];
        lastSequence.compute(key, (k, last) -> {
            previous[0] = (last == null) ? Long.MIN_VALUE : last;
            return (last == null || event.sequence() > last) ? event.sequence() : last;
        });
        return event.sequence() > previous[0] ? Verdict.ACCEPT : Verdict.STALE;
    }
}
