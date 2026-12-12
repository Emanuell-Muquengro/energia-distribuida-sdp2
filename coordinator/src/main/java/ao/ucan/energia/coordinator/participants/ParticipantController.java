package ao.ucan.energia.coordinator.participants;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;

/** GET /api/participants — vista rápida de quem está ligado à rede. */
@RestController
@RequestMapping("/api/participants")
public class ParticipantController {

    private final ParticipantRegistry registry;

    public ParticipantController(ParticipantRegistry registry) {
        this.registry = registry;
    }

    @GetMapping
    public Collection<ParticipantStatus> list() {
        return registry.all();
    }
}
