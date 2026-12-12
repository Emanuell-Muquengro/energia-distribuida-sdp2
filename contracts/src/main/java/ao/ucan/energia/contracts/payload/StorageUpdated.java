package ao.ucan.energia.contracts.payload;

/** ENERGY_STORAGE_UPDATED — estado agregado das baterias do nó (kWh = energia, kW = potência). */
public record StorageUpdated(double capacityKwh, double storedKwh, double minReserveKwh,
                             double maxChargeKw, double maxDischargeKw) {
}
