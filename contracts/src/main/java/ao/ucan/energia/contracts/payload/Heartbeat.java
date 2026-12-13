package ao.ucan.energia.contracts.payload;

import ao.ucan.energia.contracts.events.ParticipantRole;

/**
 * NODE_HEARTBEAT.
 * url = endereço HTTP público do participante (ex.: http://localhost:8082). Permite ao Coordinator
 * — e através dele ao frontend Angular — DESCOBRIR os nós sem configuração fixa.
 * Campo acrescentado depois: emissores antigos não o enviam → chega a null (o contrato tolera).
 */
public record Heartbeat(ParticipantRole role, String name, String url) {
}
