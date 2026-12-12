package ao.ucan.energia.central;

/** Parâmetros da central (secção 7 do enunciado). kW = potência, kWh = energia. */
public record CentralSettings(
        double capacityKw,          // capacidade de produção
        double currentProductionKw, // produção actual
        double storageCapacityKwh,  // capacidade de armazenamento
        double storedKwh,           // energia armazenada
        double minReserveKwh,       // reserva mínima que nunca é fornecida
        double supplyLimitKw        // potência máxima que pode ser disponibilizada à rede
) {
}
