package ao.ucan.energia.central;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Estado da Production & Reserve Central. Valores iniciais vêm da configuração
 * (application.yml) e podem ser alterados em tempo de execução por PUT /api/central.
 * synchronized: a API REST e o listener Kafka acedem em threads diferentes.
 */
@Component
public class CentralState {

    private final double intervalHours;
    private CentralSettings settings;

    public CentralState(@Value("${energia.interval-hours:1.0}") double intervalHours,
                        @Value("${energia.central.capacity-kw:10}") double capacityKw,
                        @Value("${energia.central.current-production-kw:5}") double currentProductionKw,
                        @Value("${energia.central.storage-capacity-kwh:50}") double storageCapacityKwh,
                        @Value("${energia.central.stored-kwh:30}") double storedKwh,
                        @Value("${energia.central.min-reserve-kwh:10}") double minReserveKwh,
                        @Value("${energia.central.supply-limit-kw:8}") double supplyLimitKw) {
        this.intervalHours = intervalHours;
        update(new CentralSettings(capacityKw, currentProductionKw, storageCapacityKwh, storedKwh,
                minReserveKwh, supplyLimitKw));
    }

    public synchronized CentralSettings settings() {
        return settings;
    }

    public synchronized void update(CentralSettings s) {
        require(s.capacityKw() >= 0, "capacityKw >= 0");
        require(s.currentProductionKw() >= 0 && s.currentProductionKw() <= s.capacityKw(), "currentProductionKw entre 0 e capacityKw");
        require(s.storageCapacityKwh() >= 0, "storageCapacityKwh >= 0");
        require(s.storedKwh() >= 0 && s.storedKwh() <= s.storageCapacityKwh(), "storedKwh entre 0 e storageCapacityKwh");
        require(s.minReserveKwh() >= 0 && s.minReserveKwh() <= s.storageCapacityKwh(), "minReserveKwh entre 0 e storageCapacityKwh");
        require(s.supplyLimitKw() >= 0, "supplyLimitKw >= 0");
        this.settings = s;
    }

    /**
     * Energia que a central consegue fornecer neste intervalo:
     * produção + armazenamento ACIMA da reserva, limitado pela potência máxima de fornecimento.
     */
    public synchronized double availableKwh() {
        double fromProduction = settings.currentProductionKw() * intervalHours;
        double fromStorage = Math.max(0, settings.storedKwh() - settings.minReserveKwh());
        double limit = settings.supplyLimitKw() * intervalHours;
        return Math.round(Math.min(limit, fromProduction + fromStorage) * 1000) / 1000.0;
    }

    public double intervalHours() {
        return intervalHours;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
