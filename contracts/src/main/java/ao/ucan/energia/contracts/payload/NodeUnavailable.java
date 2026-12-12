package ao.ucan.energia.contracts.payload;

import java.time.Instant;

/** ENERGY_NODE_UNAVAILABLE — publicado pelo Coordinator quando deixa de receber heartbeats. */
public record NodeUnavailable(String nodeId, Instant lastSeen) {
}
