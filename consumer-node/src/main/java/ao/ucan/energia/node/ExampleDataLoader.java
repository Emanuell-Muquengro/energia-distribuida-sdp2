package ao.ucan.energia.node;

import ao.ucan.energia.node.device.DeviceRepository;
import ao.ucan.energia.node.device.DeviceRequest;
import ao.ucan.energia.node.device.DeviceService;
import ao.ucan.energia.node.device.DeviceType;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Dados de exemplo OPCIONAIS (secção 5 do enunciado), só com --energia.seed-example=true
 * e só se o nó estiver vazio. O comportamento do sistema NÃO depende destes valores:
 * tudo pode ser alterado pela API/página.
 */
@Component
@ConditionalOnProperty(name = "energia.seed-example", havingValue = "true")
public class ExampleDataLoader implements ApplicationRunner {

    private final DeviceRepository repository;
    private final DeviceService service;

    public ExampleDataLoader(DeviceRepository repository, DeviceService service) {
        this.repository = repository;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        service.create(new DeviceRequest("Frigorífico", DeviceType.CONSUMPTION, null,
                0.2, 1, 0, 24, 1.0, null, null, null, null, null, null, null));
        service.create(new DeviceRequest("Televisor", DeviceType.CONSUMPTION, null,
                0.1, 4, 0, 24, 1.0, null, null, null, null, null, null, null));
        service.create(new DeviceRequest("Painel solar", DeviceType.PRODUCTION, null,
                null, null, null, null, null, 2.0, 2.0, null, null, null, null, null));
        service.create(new DeviceRequest("Bateria", DeviceType.STORAGE, null,
                null, null, null, null, null, null, null, 5.0, 2.0, 1.0, 2.0, 2.0));
    }
}
