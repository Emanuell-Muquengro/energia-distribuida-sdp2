package ao.ucan.energia.node.balance;

import ao.ucan.energia.node.device.Device;
import ao.ucan.energia.node.device.DeviceType;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Aplica às baterias a carga/descarga calculada para UM intervalo (FUNÇÃO PURA, sem BD → testável).
 *
 * O BalanceCalculator diz "neste intervalo as baterias carregariam X kWh" (fotografia).
 * Esta classe faz o intervalo "passar": soma/subtrai essa energia ao storedKwh de cada bateria.
 *
 * Com várias baterias, a energia é repartida em PROPORÇÃO ao que cada uma consegue receber/dar,
 * respeitando a capacidade, os limites de carga/descarga e a reserva mínima de cada uma.
 */
@Component
public class BatteryStepper {

    /** @return energia efectivamente movimentada (kWh): positiva = carregou, negativa = descarregou */
    public double apply(List<Device> devices, double chargeKwh, double dischargeKwh, double intervalHours) {
        List<Device> batteries = devices.stream()
                .filter(d -> d.getType() == DeviceType.STORAGE && d.isActive())
                .toList();

        if (chargeKwh > 0) {
            double totalRoom = batteries.stream().mapToDouble(d -> chargeRoom(d, intervalHours)).sum();
            if (totalRoom <= 0) return 0;
            double moved = 0;
            for (Device d : batteries) {
                double add = Math.min(chargeRoom(d, intervalHours), chargeKwh * chargeRoom(d, intervalHours) / totalRoom);
                d.setStoredKwh(round(Math.min(d.getCapacityKwh(), d.getStoredKwh() + add)));
                moved += add;
            }
            return round(moved);
        }

        if (dischargeKwh > 0) {
            double totalAvail = batteries.stream().mapToDouble(d -> dischargeAvail(d, intervalHours)).sum();
            if (totalAvail <= 0) return 0;
            double moved = 0;
            for (Device d : batteries) {
                double take = Math.min(dischargeAvail(d, intervalHours), dischargeKwh * dischargeAvail(d, intervalHours) / totalAvail);
                d.setStoredKwh(round(Math.max(d.getMinReserveKwh(), d.getStoredKwh() - take)));
                moved += take;
            }
            return round(-moved);
        }
        return 0;
    }

    /** O mesmo limite usado pelo BalanceCalculator: limite de carga e espaço livre. */
    private static double chargeRoom(Device d, double h) {
        return Math.max(0, Math.min(d.getMaxChargeKw() * h, d.getCapacityKwh() - d.getStoredKwh()));
    }

    /** O mesmo limite usado pelo BalanceCalculator: limite de descarga, sem tocar na reserva. */
    private static double dischargeAvail(Device d, double h) {
        return Math.max(0, Math.min(d.getMaxDischargeKw() * h, d.getStoredKwh() - d.getMinReserveKwh()));
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
