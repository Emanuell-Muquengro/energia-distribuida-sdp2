package ao.ucan.energia.contracts.payload;

/** ENERGY_NODE_RECOVERED — um nó indisponível voltou a enviar heartbeats. */
public record NodeRecovered(String nodeId) {
}
