package ao.ucan.energia.node.device;

/**
 * Evento INTERNO (Spring, dentro do processo — não é Kafka):
 * "os dispositivos mudaram, é preciso recalcular o balanço".
 */
public record DevicesChanged(String reason) {
}
