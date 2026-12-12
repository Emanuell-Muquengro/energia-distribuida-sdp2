package ao.ucan.energia.node.balance;

import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.kafka.EventPublisher;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.*;
import ao.ucan.energia.node.device.DeviceRepository;
import ao.ucan.energia.node.device.DevicesChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Recalcula o balanço local e publica o estado do nó no Kafka (tópico energy.node-state).
 *
 * Quando recalcula?
 *  - Sempre que um dispositivo muda (secção 5: "actualizar o balanço e reavaliar a rede")
 *  - Quando a hora simulada muda
 *  - Periodicamente (refresh): se o Coordinator reiniciar, volta a conhecer o estado em poucos segundos
 */
@Service
public class BalanceService {

    private static final Logger log = LoggerFactory.getLogger(BalanceService.class);

    private final DeviceRepository repository;
    private final BalanceCalculator calculator;
    private final SimulationClock clock;
    private final EventPublisher publisher;

    private volatile EnergyBalance last;

    public BalanceService(DeviceRepository repository, BalanceCalculator calculator,
                          SimulationClock clock, EventPublisher publisher) {
        this.repository = repository;
        this.calculator = calculator;
        this.clock = clock;
        this.publisher = publisher;
    }

    /**
     * AFTER_COMMIT: só reagimos DEPOIS de a alteração estar gravada na BD.
     * Se a gravação falhasse, não queremos ter anunciado à rede um estado que não existe.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDevicesChanged(DevicesChanged event) {
        recalculateAndPublish(event.reason());
    }

    @Scheduled(initialDelay = 3000, fixedRateString = "${energia.state-refresh-ms:10000}")
    public void periodicRefresh() {
        recalculateAndPublish(null);
    }

    public EnergyBalance current() {
        EnergyBalance b = last;
        return b != null ? b : recalculateAndPublish("consulta inicial");
    }

    /**
     * synchronized: pedidos REST e o refresh periódico podem chegar ao mesmo tempo (threads diferentes).
     * Sem isto, dois cálculos podiam intercalar-se e publicar um estado ANTIGO com sequência MAIS NOVA.
     */
    public synchronized EnergyBalance recalculateAndPublish(String reason) {
        EnergyBalance b = calculator.calculate(repository.findAll(), clock.currentHour(), clock.intervalHours());
        last = b;

        publisher.publish(Topics.NODE_STATE, EventType.ENERGY_PRODUCTION_UPDATED,
                new ProductionUpdated(b.productionCapacityKw(), b.currentProductionKw(), b.producedKwh()));
        publisher.publish(Topics.NODE_STATE, EventType.ENERGY_CONSUMPTION_UPDATED,
                new ConsumptionUpdated(b.demandKw(), b.consumedKwh(), b.demandByPriority()));
        publisher.publish(Topics.NODE_STATE, EventType.ENERGY_STORAGE_UPDATED,
                new StorageUpdated(b.storageCapacityKwh(), b.storedKwh(), b.minReserveKwh(),
                        b.maxChargeKw(), b.maxDischargeKw()));

        // O resultado final: excedente OU défice. Equilibrado = excedente 0 (limpa um défice anterior).
        if (b.status() == EnergyBalance.Status.DEFICIT) {
            publisher.publish(Topics.NODE_STATE, EventType.ENERGY_DEFICIT_DETECTED,
                    new DeficitDetected(b.deficitKwh(), b.unmetByPriority()));
        } else {
            publisher.publish(Topics.NODE_STATE, EventType.ENERGY_SURPLUS_DETECTED,
                    new SurplusDetected(b.surplusKwh()));
        }

        if (reason != null) {
            log.info("⚡ Balanço recalculado ({}): produção={} kWh, consumo={} kWh, bateria +{}/-{} kWh → {} {}",
                    reason, b.producedKwh(), b.consumedKwh(), b.chargeKwh(), b.dischargeKwh(), b.status(),
                    b.status() == EnergyBalance.Status.DEFICIT ? b.deficitKwh() + " kWh" : b.surplusKwh() + " kWh");
        }
        return b;
    }
}
