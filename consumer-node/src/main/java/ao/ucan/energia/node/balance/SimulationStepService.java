package ao.ucan.energia.node.balance;

import ao.ucan.energia.node.device.Device;
import ao.ucan.energia.node.device.DeviceRepository;
import ao.ucan.energia.node.device.DeviceType;
import ao.ucan.energia.node.device.DevicesChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * "Avançar 1 hora": faz passar um intervalo de simulação.
 *  1. Calcula o balanço da hora actual (a mesma fotografia que o nó publica).
 *  2. Aplica às baterias a carga/descarga desse intervalo → o storedKwh muda e fica gravado na BD.
 *  3. Avança a hora simulada (+1).
 *  4. Lança DevicesChanged → depois do COMMIT o BalanceService recalcula e publica no Kafka.
 *
 * É accionado pelo utilizador (não automático) para a simulação ser previsível nas demonstrações.
 * Nota: só conta a energia LOCAL (produção, consumo e baterias); a energia recebida da rede
 * é um acordo lógico entre nós e não altera as baterias.
 */
@Service
public class SimulationStepService {

    private static final Logger log = LoggerFactory.getLogger(SimulationStepService.class);

    private final DeviceRepository repository;
    private final BalanceCalculator calculator;
    private final BatteryStepper stepper;
    private final SimulationClock clock;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    public SimulationStepService(DeviceRepository repository, BalanceCalculator calculator, BatteryStepper stepper,
                                 SimulationClock clock, ApplicationEventPublisher events,
                                 PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.calculator = calculator;
        this.stepper = stepper;
        this.clock = clock;
        this.events = events;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public record StepResult(int fromHour, int toHour, double storedBeforeKwh, double storedAfterKwh, double movedKwh) {
    }

    /**
     * synchronized + transacção DENTRO do bloco: a transacção é confirmada (commit) antes de o lock ser libertado.
     * Assim dois cliques seguidos nunca aplicam o mesmo intervalo duas vezes.
     * (Com @Transactional + synchronized, o commit acontecia DEPOIS de sair do método, já fora do lock.)
     */
    public synchronized StepResult advanceOneHour() {
        return tx.execute(status -> step());
    }

    private StepResult step() {
        List<Device> devices = repository.findAll();
        int from = clock.currentHour();
        double h = clock.intervalHours();

        EnergyBalance b = calculator.calculate(devices, from, h);
        double before = storedTotal(devices);
        double moved = stepper.apply(devices, b.chargeKwh(), b.dischargeKwh(), h);
        repository.saveAll(devices);           // entidades geridas: o JPA grava as alterações no commit

        int to = (from + 1) % 24;
        clock.setHour(to);
        double after = storedTotal(devices);

        String reason = String.format("avançou 1 h (%dh → %dh), baterias %.2f → %.2f kWh", from, to, before, after);
        log.info("⏩ {}", reason);
        events.publishEvent(new DevicesChanged(reason));
        return new StepResult(from, to, before, after, moved);
    }

    private static double storedTotal(List<Device> devices) {
        return devices.stream()
                .filter(d -> d.getType() == DeviceType.STORAGE && d.isActive())
                .mapToDouble(Device::getStoredKwh).sum();
    }
}
