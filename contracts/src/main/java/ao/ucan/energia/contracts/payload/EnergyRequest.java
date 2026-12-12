package ao.ucan.energia.contracts.payload;

/** ENERGY_REQUEST_CREATED — pedido de energia (ex.: Coordinator → Central). */
public record EnergyRequest(String requestId, String requesterId, double kwh, int priority) {
}
