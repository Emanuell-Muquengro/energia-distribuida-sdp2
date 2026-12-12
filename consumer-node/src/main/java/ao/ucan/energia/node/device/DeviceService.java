package ao.ucan.energia.node.device;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Regras de negócio dos dispositivos.
 * Cada alteração dispara DevicesChanged → o BalanceService recalcula e publica no Kafka
 * (mas só DEPOIS de a transacção ser gravada — ver BalanceService).
 */
@Service
public class DeviceService {

    private final DeviceRepository repository;
    private final ApplicationEventPublisher events;

    public DeviceService(DeviceRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<DeviceResponse> list() {
        return repository.findAll().stream().map(DeviceResponse::from).toList();
    }

    @Transactional
    public DeviceResponse create(DeviceRequest request) {
        Device device = new Device(request.name(), request.type());
        apply(device, request);
        Device saved = repository.save(device);
        events.publishEvent(new DevicesChanged("adicionado " + describe(saved)));
        return DeviceResponse.from(saved);
    }

    @Transactional
    public DeviceResponse update(Long id, DeviceRequest request) {
        Device device = find(id);
        if (device.getType() != request.type()) {
            throw new IllegalArgumentException("Não é possível mudar o tipo de um dispositivo (remova e crie outro)");
        }
        apply(device, request);
        events.publishEvent(new DevicesChanged("configurado " + describe(device)));
        return DeviceResponse.from(device);
    }

    @Transactional
    public DeviceResponse changeStatus(Long id, DeviceStatus status) {
        Device device = find(id);
        device.setStatus(status);
        events.publishEvent(new DevicesChanged(describe(device) + " → " + status));
        return DeviceResponse.from(device);
    }

    @Transactional
    public void delete(Long id) {
        Device device = find(id);
        repository.delete(device);
        events.publishEvent(new DevicesChanged("removido " + describe(device)));
    }

    private Device find(Long id) {
        return repository.findById(id).orElseThrow(() -> new DeviceNotFoundException(id));
    }

    private static String describe(Device d) {
        return d.getType() + " '" + d.getName() + "'";
    }

    /** Copia os campos do pedido para a entidade, aplicando valores por defeito e validando por tipo. */
    private void apply(Device d, DeviceRequest r) {
        d.setName(r.name());
        if (r.status() != null) {
            d.setStatus(r.status());
        }
        switch (r.type()) {
            case CONSUMPTION -> {
                require(r.powerKw() != null && r.powerKw() > 0, "powerKw (potência de consumo) tem de ser > 0");
                int priority = r.priority() == null ? 3 : r.priority();
                int start = r.startHour() == null ? 0 : r.startHour();
                int end = r.endHour() == null ? 24 : r.endHour();
                double duty = r.dutyCycle() == null ? 1.0 : r.dutyCycle();
                require(priority >= 1 && priority <= 5, "priority tem de estar entre 1 (mais importante) e 5");
                require(start >= 0 && start <= 24 && end >= 0 && end <= 24, "startHour/endHour entre 0 e 24");
                require(duty > 0 && duty <= 1, "dutyCycle entre 0 (exclusivo) e 1");
                d.setPowerKw(r.powerKw());
                d.setPriority(priority);
                d.setStartHour(start);
                d.setEndHour(end);
                d.setDutyCycle(duty);
            }
            case PRODUCTION -> {
                require(r.capacityKw() != null && r.capacityKw() > 0, "capacityKw (capacidade de produção) tem de ser > 0");
                double current = r.currentProductionKw() == null ? r.capacityKw() : r.currentProductionKw();
                require(current >= 0 && current <= r.capacityKw(), "currentProductionKw entre 0 e capacityKw");
                d.setCapacityKw(r.capacityKw());
                d.setCurrentProductionKw(current);
            }
            case STORAGE -> {
                require(r.capacityKwh() != null && r.capacityKwh() > 0, "capacityKwh (capacidade da bateria) tem de ser > 0");
                double stored = r.storedKwh() == null ? 0 : r.storedKwh();
                double reserve = r.minReserveKwh() == null ? 0 : r.minReserveKwh();
                require(stored >= 0 && stored <= r.capacityKwh(), "storedKwh entre 0 e capacityKwh");
                require(reserve >= 0 && reserve <= r.capacityKwh(), "minReserveKwh entre 0 e capacityKwh");
                require(r.maxChargeKw() != null && r.maxChargeKw() > 0, "maxChargeKw (limite de carga) tem de ser > 0");
                require(r.maxDischargeKw() != null && r.maxDischargeKw() > 0, "maxDischargeKw (limite de descarga) tem de ser > 0");
                d.setCapacityKwh(r.capacityKwh());
                d.setStoredKwh(stored);
                d.setMinReserveKwh(reserve);
                d.setMaxChargeKw(r.maxChargeKw());
                d.setMaxDischargeKw(r.maxDischargeKw());
            }
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
