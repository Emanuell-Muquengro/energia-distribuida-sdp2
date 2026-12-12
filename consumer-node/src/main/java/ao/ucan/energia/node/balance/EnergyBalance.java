package ao.ucan.energia.node.balance;

import ao.ucan.energia.contracts.payload.PriorityDemand;

import java.util.List;

/**
 * Resultado do cálculo do balanço do nó para UM intervalo (por defeito 1 hora).
 * Valores em kW = potência; valores em kWh = energia no intervalo.
 */
public record EnergyBalance(
        int hour,
        double intervalHours,
        // produção
        double productionCapacityKw,
        double currentProductionKw,
        double producedKwh,
        // consumo
        double demandKw,
        double consumedKwh,
        List<PriorityDemand> demandByPriority,
        // armazenamento (agregado de todas as baterias activas)
        double storageCapacityKwh,
        double storedKwh,
        double minReserveKwh,
        double maxChargeKw,
        double maxDischargeKw,
        // resultado
        double netKwh,          // produção - consumo (antes das baterias)
        double chargeKwh,       // quanto do excedente vai para as baterias
        double dischargeKwh,    // quanto as baterias cobrem do défice
        double surplusKwh,      // excedente que sobra para oferecer à rede
        double deficitKwh,      // energia em falta que é preciso pedir à rede
        List<PriorityDemand> unmetByPriority,
        Status status
) {
    public enum Status { SURPLUS, DEFICIT, BALANCED }
}
