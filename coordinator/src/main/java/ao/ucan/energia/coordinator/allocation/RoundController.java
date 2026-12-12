package ao.ucan.energia.coordinator.allocation;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rounds")
public class RoundController {

    private final AllocationCoordinator coordinator;

    public RoundController(AllocationCoordinator coordinator) {
        this.coordinator = coordinator;
    }

    @GetMapping("/current")
    public ResponseEntity<AllocationRound.RoundView> current() {
        return ResponseEntity.of(coordinator.currentView());
    }

    @GetMapping
    public List<AllocationRound.RoundView> history() {
        return coordinator.historyView();
    }

    /** Força uma reavaliação imediata (útil na demonstração). */
    @PostMapping
    public AllocationRound.RoundView runNow() {
        return coordinator.runRound("pedido manual");
    }
}
