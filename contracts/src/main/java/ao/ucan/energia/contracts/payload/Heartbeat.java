package ao.ucan.energia.contracts.payload;

import ao.ucan.energia.contracts.events.ParticipantRole;

/** NODE_HEARTBEAT */
public record Heartbeat(ParticipantRole role, String name) {
}
