package ao.ucan.energia.node.device;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Configuração dinâmica dos dispositivos (secção 5 do enunciado):
 * adicionar, remover, activar/desactivar e configurar — sem mexer no código nem reiniciar.
 */
@RestController
@RequestMapping("/api/devices")
public class DeviceController {

    private final DeviceService service;

    public DeviceController(DeviceService service) {
        this.service = service;
    }

    @GetMapping
    public List<DeviceResponse> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DeviceResponse create(@Valid @RequestBody DeviceRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public DeviceResponse update(@PathVariable Long id, @Valid @RequestBody DeviceRequest request) {
        return service.update(id, request);
    }

    /** Ex.: PATCH /api/devices/3/status?value=INACTIVE */
    @PatchMapping("/{id}/status")
    public DeviceResponse changeStatus(@PathVariable Long id, @RequestParam("value") DeviceStatus value) {
        return service.changeStatus(id, value);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
