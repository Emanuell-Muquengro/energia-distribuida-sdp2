package ao.ucan.energia.contracts.payload;

import java.util.List;

/** ENERGY_CONSUMPTION_UPDATED — consumo previsto no intervalo, separado por prioridade. */
public record ConsumptionUpdated(double currentDemandKw, double consumedKwh, List<PriorityDemand> demandByPriority) {
}
