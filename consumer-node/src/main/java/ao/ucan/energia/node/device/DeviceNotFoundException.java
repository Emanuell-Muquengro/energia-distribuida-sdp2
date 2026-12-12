package ao.ucan.energia.node.device;

public class DeviceNotFoundException extends RuntimeException {
    public DeviceNotFoundException(Long id) {
        super("Dispositivo " + id + " não encontrado");
    }
}
