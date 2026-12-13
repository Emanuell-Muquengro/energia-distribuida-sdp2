package ao.ucan.energia.coordinator.leader;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/leader — esta instância é líder ou está em standby? */
@RestController
@RequestMapping("/api/leader")
public class LeaderController {

    private final LeaderElection election;

    public LeaderController(LeaderElection election) {
        this.election = election;
    }

    @GetMapping
    public LeaderElection.LeaderView get() {
        return election.view();
    }
}
