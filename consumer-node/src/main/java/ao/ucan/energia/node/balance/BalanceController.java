package ao.ucan.energia.node.balance;

import ao.ucan.energia.contracts.events.ParticipantIdentity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class BalanceController {

    private final BalanceService balanceService;
    private final SimulationClock clock;
    private final ParticipantIdentity me;
    private final SimulationStepService stepService;

    public BalanceController(BalanceService balanceService, SimulationClock clock, ParticipantIdentity me,
                             SimulationStepService stepService) {
        this.balanceService = balanceService;
        this.clock = clock;
        this.me = me;
        this.stepService = stepService;
    }

    /** Identidade do nó (usada pela página web). */
    @GetMapping("/node")
    public ParticipantIdentity node() {
        return me;
    }

    @GetMapping("/balance")
    public EnergyBalance balance() {
        return balanceService.current();
    }

    @GetMapping("/simulation")
    public Map<String, Object> simulation() {
        return Map.of("hour", clock.currentHour(), "simulated", clock.isSimulated(),
                "intervalHours", clock.intervalHours());
    }

    /** Fixa a hora simulada (ex.: PUT /api/simulation/hour?value=20). */
    @PutMapping("/simulation/hour")
    public EnergyBalance setHour(@RequestParam("value") int value) {
        clock.setHour(value);
        return balanceService.recalculateAndPublish("hora simulada = " + value + "h");
    }

    /** Volta a usar a hora real. */
    @DeleteMapping("/simulation/hour")
    public EnergyBalance resetHour() {
        clock.setHour(null);
        return balanceService.recalculateAndPublish("hora real");
    }

    /** Faz passar 1 hora: aplica a carga/descarga às baterias e avança a hora simulada. */
    @PostMapping("/simulation/advance")
    public SimulationStepService.StepResult advance() {
        return stepService.advanceOneHour();
    }
}
