package ao.ucan.energia.contracts.events;

/**
 * Identidade do processo que está a correr (quem sou eu?).
 * Cada aplicação define um bean deste tipo a partir da sua configuração,
 * por isso o mesmo JAR do consumer-node pode correr como "node-a", "node-b", ...
 */
public record ParticipantIdentity(String id, ParticipantRole role, String name) {
}
