package ao.ucan.energia.contracts.payload;

/** ENERGY_SURPLUS_DETECTED — excedente que o nó pode disponibilizar à rede. */
public record SurplusDetected(double surplusKwh) {
}
