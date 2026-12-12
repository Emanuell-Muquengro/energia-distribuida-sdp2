package ao.ucan.energia.node.device;

/**
 * Estado de um dispositivo. Só os ACTIVE entram no balanço.
 * Correspondência com o enunciado: ACTIVE = ligado/activo/disponível,
 * INACTIVE = desligado/inactivo, UNAVAILABLE = indisponível (avariado, em manutenção).
 */
public enum DeviceStatus {
    ACTIVE,
    INACTIVE,
    UNAVAILABLE
}
