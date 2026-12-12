package ao.ucan.energia.contracts.payload;

/** ENERGY_OFFER_CREATED — energia disponibilizada (ex.: resposta da Central a um pedido). */
public record EnergyOffer(String offerId, String providerId, double kwh, String inReplyToRequestId) {
}
