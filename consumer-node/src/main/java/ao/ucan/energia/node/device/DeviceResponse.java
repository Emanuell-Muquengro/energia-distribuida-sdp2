package ao.ucan.energia.node.device;

/** DTO de saída: não expomos a entidade JPA directamente na API. */
public record DeviceResponse(
        Long id, String name, DeviceType type, DeviceStatus status,
        Double powerKw, Integer priority, Integer startHour, Integer endHour, Double dutyCycle,
        Double capacityKw, Double currentProductionKw,
        Double capacityKwh, Double storedKwh, Double minReserveKwh, Double maxChargeKw, Double maxDischargeKw
) {
    public static DeviceResponse from(Device d) {
        return new DeviceResponse(
                d.getId(), d.getName(), d.getType(), d.getStatus(),
                d.getPowerKw(), d.getPriority(), d.getStartHour(), d.getEndHour(), d.getDutyCycle(),
                d.getCapacityKw(), d.getCurrentProductionKw(),
                d.getCapacityKwh(), d.getStoredKwh(), d.getMinReserveKwh(), d.getMaxChargeKw(), d.getMaxDischargeKw());
    }
}
