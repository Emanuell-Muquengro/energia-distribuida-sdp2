package ao.ucan.energia.coordinator.participants;

import ao.ucan.energia.contracts.events.ParticipantRole;

import java.time.Instant;

/**
 * Estado conhecido de um participante. É IMUTÁVEL (record): para mudar,
 * cria-se um novo objecto. Isso evita que dois threads alterem o mesmo objecto ao mesmo tempo.
 */
public record ParticipantStatus(String id, ParticipantRole role, String name, String url,
                                Instant lastSeen, boolean available) {
}
