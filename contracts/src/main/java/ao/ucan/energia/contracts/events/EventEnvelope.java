package ao.ucan.energia.contracts.events;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

/**
 * Envelope comum a TODAS as mensagens Kafka.
 *
 * @param eventId       identificador único da mensagem → permite detectar DUPLICADOS
 * @param type          tipo do evento (diz como interpretar o payload)
 * @param sourceId      quem emitiu (ex.: "node-a"); é também a CHAVE DE PARTIÇÃO
 * @param sourceRole    papel de quem emitiu
 * @param sequence      número crescente por emissor → permite detectar eventos ATRASADOS/fora de ordem
 * @param occurredAt    quando o evento aconteceu (relógio do emissor)
 * @param correlationId liga eventos relacionados (ex.: pedido → oferta → alocação); pode ser null
 * @param payload       conteúdo específico do evento (ver pacote "payload")
 */
public record EventEnvelope(
        UUID eventId,
        EventType type,
        String sourceId,
        ParticipantRole sourceRole,
        long sequence,
        Instant occurredAt,
        String correlationId,
        JsonNode payload
) {
}
