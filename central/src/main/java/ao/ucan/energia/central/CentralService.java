package ao.ucan.energia.central;

import ao.ucan.energia.contracts.events.EventType;
import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.kafka.EventPublisher;
import ao.ucan.energia.contracts.kafka.Topics;
import ao.ucan.energia.contracts.payload.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class CentralService {

    private static final Logger log = LoggerFactory.getLogger(CentralService.class);

    private final CentralState state;
    private final EventPublisher publisher;
    private final ParticipantIdentity me;

    public CentralService(CentralState state, EventPublisher publisher, ParticipantIdentity me) {
        this.state = state;
        this.publisher = publisher;
        this.me = me;
    }

    /** Responde a um ENERGY_REQUEST_CREATED com um ENERGY_OFFER_CREATED. */
    public void handleRequest(EnergyRequest request, String correlationId) {
        double available = state.availableKwh();
        double offered = Math.min(request.kwh(), available);
        publisher.publish(Topics.MARKET, EventType.ENERGY_OFFER_CREATED,
                new EnergyOffer(UUID.randomUUID().toString().substring(0, 8), me.id(), offered, request.requestId()),
                correlationId);
        if (offered < request.kwh()) {
            log.warn("🏭 Pedido {}: {} kWh pedidos, só {} kWh disponíveis → oferta parcial",
                    request.requestId(), request.kwh(), offered);
        } else {
            log.info("🏭 Pedido {}: oferta de {} kWh (disponível {} kWh)", request.requestId(), offered, available);
        }
    }

    /** Publica o estado da central (o Coordinator mostra-o no dashboard). */
    @Scheduled(initialDelay = 3000, fixedRateString = "${energia.state-refresh-ms:10000}")
    public void publishState() {
        CentralSettings s = state.settings();
        double hours = state.intervalHours();
        publisher.publish(Topics.NODE_STATE, EventType.ENERGY_PRODUCTION_UPDATED,
                new ProductionUpdated(s.capacityKw(), s.currentProductionKw(), s.currentProductionKw() * hours));
        publisher.publish(Topics.NODE_STATE, EventType.ENERGY_STORAGE_UPDATED,
                new StorageUpdated(s.storageCapacityKwh(), s.storedKwh(), s.minReserveKwh(), s.supplyLimitKw(), s.supplyLimitKw()));
        // Para a Central, "excedente" = energia disponível para fornecer à rede neste intervalo
        publisher.publish(Topics.NODE_STATE, EventType.ENERGY_SURPLUS_DETECTED, new SurplusDetected(state.availableKwh()));
    }
}
