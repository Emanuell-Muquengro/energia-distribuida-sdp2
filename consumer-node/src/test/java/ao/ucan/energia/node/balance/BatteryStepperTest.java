package ao.ucan.energia.node.balance;

import ao.ucan.energia.node.device.Device;
import ao.ucan.energia.node.device.DeviceStatus;
import ao.ucan.energia.node.device.DeviceType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** "Avançar 1 hora": a carga/descarga calculada passa a alterar de facto o storedKwh das baterias. */
class BatteryStepperTest {

    private static final double EPS = 1e-6;
    private final BatteryStepper stepper = new BatteryStepper();
    private final BalanceCalculator calculator = new BalanceCalculator();

    @Test
    void excedenteCarregaABateriaDepoisDeUmaHora() {
        Device painel = new Device("Painel", DeviceType.PRODUCTION);
        painel.setCapacityKw(2.0);
        painel.setCurrentProductionKw(2.0);
        Device bateria = bateria("Bateria", 5.0, 2.0, 1.0, 2.0, 2.0);
        List<Device> devices = List.of(painel, bateria);

        EnergyBalance b = calculator.calculate(devices, 12, 1.0);   // 2 kWh produzidos, nada consumido
        double moved = stepper.apply(devices, b.chargeKwh(), b.dischargeKwh(), 1.0);

        assertEquals(2.0, moved, EPS);
        assertEquals(4.0, bateria.getStoredKwh(), EPS);              // 2 → 4 kWh
    }

    @Test
    void deficitDescarregaSemTocarNaReserva() {
        Device bateria = bateria("Bateria", 10.0, 6.0, 5.0, 3.0, 3.0);
        double moved = stepper.apply(List.of(bateria), 0, 3.0, 1.0);  // pede 3, só há 1 acima da reserva
        assertEquals(-1.0, moved, EPS);
        assertEquals(5.0, bateria.getStoredKwh(), EPS);
    }

    @Test
    void repartePorVariasBateriasEIgnoraInactivas() {
        Device a = bateria("A", 10.0, 0.0, 0.0, 2.0, 2.0);   // pode receber 2
        Device b = bateria("B", 10.0, 0.0, 0.0, 6.0, 6.0);   // pode receber 6
        Device off = bateria("Off", 10.0, 0.0, 0.0, 5.0, 5.0);
        off.setStatus(DeviceStatus.INACTIVE);
        stepper.apply(List.of(a, b, off), 4.0, 0, 1.0);       // 4 kWh repartidos 1:3
        assertEquals(1.0, a.getStoredKwh(), EPS);
        assertEquals(3.0, b.getStoredKwh(), EPS);
        assertEquals(0.0, off.getStoredKwh(), EPS);
    }

    private static Device bateria(String nome, double cap, double stored, double reserve, double maxIn, double maxOut) {
        Device d = new Device(nome, DeviceType.STORAGE);
        d.setCapacityKwh(cap);
        d.setStoredKwh(stored);
        d.setMinReserveKwh(reserve);
        d.setMaxChargeKw(maxIn);
        d.setMaxDischargeKw(maxOut);
        return d;
    }
}
