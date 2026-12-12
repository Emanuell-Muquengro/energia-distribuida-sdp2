package ao.ucan.energia.node.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * DTO de entrada (POST/PUT). Os campos por tipo são opcionais aqui;
 * as regras específicas de cada tipo são verificadas no DeviceService.
 */
public record DeviceRequest(
        @NotBlank String name,
        @NotNull DeviceType type,
        DeviceStatus status,
        // consumo
        Double powerKw,
        Integer priority,
        Integer startHour,
        Integer endHour,
        Double dutyCycle,
        // produção
        Double capacityKw,
        Double currentProductionKw,
        // armazenamento
        Double capacityKwh,
        Double storedKwh,
        Double minReserveKwh,
        Double maxChargeKw,
        Double maxDischargeKw
) {
}
