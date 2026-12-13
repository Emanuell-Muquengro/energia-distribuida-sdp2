package ao.ucan.energia.coordinator.allocation;

import ao.ucan.energia.coordinator.leader.LeaderElection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rounds")
public class RoundController {

    private final AllocationCoordinator coordinator;
    private final LeaderElection election;

    public RoundController(AllocationCoordinator coordinator, LeaderElection election) {
        this.coordinator = coordinator;
        this.election = election;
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
    public ResponseEntity<AllocationRound.RoundView> runNow() {
        if (!election.isLeader()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();   // standby não faz rondas
        }
        return ResponseEntity.ok(coordinator.runRound("pedido manual"));
    }
}
