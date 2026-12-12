package ao.ucan.energia.node.balance;

import ao.ucan.energia.contracts.payload.PriorityDemand;
import ao.ucan.energia.node.device.Device;
import ao.ucan.energia.node.device.DeviceStatus;
import ao.ucan.energia.node.device.DeviceType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes funcionais do cálculo do balanço, com o exemplo da secção 5 do enunciado:
 * frigorífico 0,2 kW, televisor 0,1 kW, painel solar 2 kW, bateria 5 kWh.
 */
class BalanceCalculatorTest {

    private static final double EPS = 1e-6;
    private final BalanceCalculator calculator = new BalanceCalculator();
    private List<Device> devices;
    private Device painel;

    @BeforeEach
    void exemploDoEnunciado() {
        devices = new ArrayList<>();
        devices.add(consumo("Frigorífico", 0.2, 1));
        devices.add(consumo("Televisor", 0.1, 4));
        painel = new Device("Painel solar", DeviceType.PRODUCTION);
        painel.setCapacityKw(2.0);
        painel.setCurrentProductionKw(2.0);
        devices.add(painel);
        Device bateria = new Device("Bateria", DeviceType.STORAGE);
        bateria.setCapacityKwh(5.0);
        bateria.setStoredKwh(2.0);
        bateria.setMinReserveKwh(1.0);
        bateria.setMaxChargeKw(2.0);
        bateria.setMaxDischargeKw(2.0);
        devices.add(bateria);
    }

    @Test
    void excedenteVaiPrimeiroParaABateria() {
        EnergyBalance b = calculator.calculate(devices, 12, 1.0);
        assertEquals(2.0, b.producedKwh(), EPS);
        assertEquals(0.3, b.consumedKwh(), EPS);
        assertEquals(1.7, b.chargeKwh(), EPS);      // cabe na bateria (limite 2 kW, espaço 3 kWh)
        assertEquals(0.0, b.surplusKwh(), EPS);
        assertEquals(EnergyBalance.Status.BALANCED, b.status());
    }

    @Test
    void adicionarArCondicionadoActualizaOBalanco() {
        devices.add(consumo("Ar condicionado", 1.5, 3));
        EnergyBalance b = calculator.calculate(devices, 12, 1.0);
        assertEquals(1.8, b.consumedKwh(), EPS);
        assertEquals(0.2, b.chargeKwh(), EPS);
        assertEquals(0.0, b.deficitKwh(), EPS);
    }

    @Test
    void semProducaoUsaBateriaAcimaDaReservaEDepoisDefice() {
        devices.add(consumo("Ar condicionado", 1.5, 3));
        painel.setStatus(DeviceStatus.INACTIVE);
        EnergyBalance b = calculator.calculate(devices, 12, 1.0);
        assertEquals(1.0, b.dischargeKwh(), EPS);   // só 2 - 1 (reserva) = 1 kWh disponível
        assertEquals(0.8, b.deficitKwh(), EPS);
        assertEquals(EnergyBalance.Status.DEFICIT, b.status());
        // prioridade 1 (frigorífico) é coberta; ficam por satisfazer a 3 (AC) e a 4 (TV)
        assertEquals(List.of(new PriorityDemand(3, 0.7), new PriorityDemand(4, 0.1)), b.unmetByPriority());
    }

    @Test
    void excedenteQuandoABateriaEstaCheia() {
        Device bateria = devices.get(3);
        bateria.setStoredKwh(5.0);
        EnergyBalance b = calculator.calculate(devices, 12, 1.0);
        assertEquals(1.7, b.surplusKwh(), EPS);
        assertEquals(EnergyBalance.Status.SURPLUS, b.status());
    }

    @Test
    void perfilDeUtilizacaoRespeitaOHorario() {
        Device tvNoite = consumo("TV à noite", 0.5, 4);
        tvNoite.setStartHour(18);
        tvNoite.setEndHour(23);
        devices.add(tvNoite);
        assertEquals(0.3, calculator.calculate(devices, 12, 1.0).consumedKwh(), EPS); // ao meio-dia não conta
        assertEquals(0.8, calculator.calculate(devices, 20, 1.0).consumedKwh(), EPS); // às 20h conta
    }

    @Test
    void potenciaNominalNaoEConsumoContinuo() {
        Device frigorifico = devices.get(0);
        frigorifico.setDutyCycle(0.5);               // compressor liga metade do tempo
        assertEquals(0.2, calculator.calculate(devices, 12, 1.0).consumedKwh(), EPS); // 0,1 + 0,1
    }

    private static Device consumo(String nome, double kw, int prioridade) {
        Device d = new Device(nome, DeviceType.CONSUMPTION);
        d.setPowerKw(kw);
        d.setPriority(prioridade);
        d.setStartHour(0);
        d.setEndHour(24);
        d.setDutyCycle(1.0);
        return d;
    }
}
