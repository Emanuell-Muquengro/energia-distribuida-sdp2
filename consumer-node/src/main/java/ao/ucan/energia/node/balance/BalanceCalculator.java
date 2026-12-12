package ao.ucan.energia.node.balance;

import ao.ucan.energia.contracts.payload.PriorityDemand;
import ao.ucan.energia.node.device.Device;
import ao.ucan.energia.node.device.DeviceType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Cálculo do balanço energético local. É uma FUNÇÃO PURA (não acede a BD nem Kafka):
 * recebe os dispositivos e devolve o balanço → fácil de testar (ver BalanceCalculatorTest).
 *
 * Regras (secção 8 do enunciado):
 *  1. Energia consumida = potência × fracção de utilização × duração do intervalo,
 *     só para dispositivos ACTIVOS e dentro do seu perfil de horário.
 *  2. Excedente (produção > consumo): primeiro carrega as baterias (limite de carga e capacidade),
 *     o resto é excedente disponibilizável.
 *  3. Défice (produção < consumo): usa as baterias ACIMA da reserva mínima (limite de descarga);
 *     o que faltar é défice a pedir à rede.
 *  4. A energia local é atribuída por PRIORIDADE (1 primeiro) → sabemos o que fica por satisfazer.
 */
@Component
public class BalanceCalculator {

    public EnergyBalance calculate(List<Device> devices, int hour, double intervalHours) {
        // ---------- produção ----------
        double capacityKw = 0, productionKw = 0;
        for (Device d : devices) {
            if (d.getType() == DeviceType.PRODUCTION && d.isActive()) {
                capacityKw += d.getCapacityKw();
                productionKw += Math.min(d.getCurrentProductionKw(), d.getCapacityKw());
            }
        }
        double producedKwh = productionKw * intervalHours;

        // ---------- consumo (agrupado por prioridade, ordenado 1 → 5) ----------
        double demandKw = 0;
        Map<Integer, Double> demandByPriority = new TreeMap<>();
        for (Device d : devices) {
            if (d.getType() == DeviceType.CONSUMPTION && d.isActive() && d.consumesAt(hour)) {
                double averageKw = d.getPowerKw() * d.getDutyCycle();
                demandKw += averageKw;
                demandByPriority.merge(d.getPriority(), averageKw * intervalHours, Double::sum);
            }
        }
        double consumedKwh = demandKw * intervalHours;

        // ---------- armazenamento ----------
        double storageCapacity = 0, stored = 0, reserve = 0, maxChargeKw = 0, maxDischargeKw = 0;
        double chargeRoomKwh = 0;       // quanto ainda conseguimos carregar neste intervalo
        double dischargeAvailKwh = 0;   // quanto conseguimos tirar sem tocar na reserva
        for (Device d : devices) {
            if (d.getType() == DeviceType.STORAGE && d.isActive()) {
                storageCapacity += d.getCapacityKwh();
                stored += d.getStoredKwh();
                reserve += d.getMinReserveKwh();
                maxChargeKw += d.getMaxChargeKw();
                maxDischargeKw += d.getMaxDischargeKw();
                chargeRoomKwh += Math.min(d.getMaxChargeKw() * intervalHours, d.getCapacityKwh() - d.getStoredKwh());
                dischargeAvailKwh += Math.max(0, Math.min(d.getMaxDischargeKw() * intervalHours,
                        d.getStoredKwh() - d.getMinReserveKwh()));
            }
        }

        // ---------- balanço ----------
        double net = producedKwh - consumedKwh;
        double charge = 0, discharge = 0, surplus = 0, deficit = 0;
        if (net >= 0) {
            charge = Math.min(net, chargeRoomKwh);
            surplus = net - charge;
        } else {
            discharge = Math.min(-net, dischargeAvailKwh);
            deficit = -net - discharge;
        }

        // ---------- o que fica por satisfazer, por prioridade ----------
        double localSupply = producedKwh + discharge;
        List<PriorityDemand> demands = new ArrayList<>();
        List<PriorityDemand> unmet = new ArrayList<>();
        for (Map.Entry<Integer, Double> e : demandByPriority.entrySet()) {
            double need = e.getValue();
            double covered = Math.min(localSupply, need);
            localSupply -= covered;
            demands.add(new PriorityDemand(e.getKey(), round(need)));
            if (need - covered > 1e-9) {
                unmet.add(new PriorityDemand(e.getKey(), round(need - covered)));
            }
        }

        EnergyBalance.Status status = surplus > 1e-9 ? EnergyBalance.Status.SURPLUS
                : deficit > 1e-9 ? EnergyBalance.Status.DEFICIT
                : EnergyBalance.Status.BALANCED;

        return new EnergyBalance(hour, intervalHours,
                round(capacityKw), round(productionKw), round(producedKwh),
                round(demandKw), round(consumedKwh), demands,
                round(storageCapacity), round(stored), round(reserve), round(maxChargeKw), round(maxDischargeKw),
                round(net), round(charge), round(discharge), round(surplus), round(deficit),
                unmet, status);
    }

    /** Arredonda a 3 casas decimais (evita 0.30000000000000004 nos ecrãs e eventos). */
    static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
