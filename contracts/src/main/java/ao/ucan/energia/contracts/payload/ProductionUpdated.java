package ao.ucan.energia.contracts.payload;

/** ENERGY_PRODUCTION_UPDATED — produção do nó no intervalo actual. */
public record ProductionUpdated(double capacityKw, double currentProductionKw, double producedKwh) {
}
