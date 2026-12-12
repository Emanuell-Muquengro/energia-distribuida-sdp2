package ao.ucan.energia.central;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * GET /api/central → parâmetros e energia disponível
 * PUT /api/central → altera parâmetros em tempo de execução (ex.: reduzir o limite para demonstrar insuficiência)
 */
@RestController
@RequestMapping("/api/central")
public class CentralController {

    private final CentralState state;
    private final CentralService service;

    public CentralController(CentralState state, CentralService service) {
        this.state = state;
        this.service = service;
    }

    @GetMapping
    public Map<String, Object> get() {
        return Map.of("settings", state.settings(), "availableKwh", state.availableKwh());
    }

    @PutMapping
    public Map<String, Object> update(@RequestBody CentralSettings settings) {
        state.update(settings);
        service.publishState();
        return get();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }
}
