package ao.ucan.energia.coordinator;

import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.events.ParticipantRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Coordinator: recolhe o estado de todos os participantes, detecta falhas
 * e (nas próximas etapas) calcula a distribuição de energia.
 */
@SpringBootApplication(scanBasePackages = "ao.ucan.energia")
@EnableScheduling
public class CoordinatorApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoordinatorApplication.class, args);
    }

    /** Cada instância tem o seu id (coordinator-1, coordinator-2...) — ver LeaderElection. */
    @Bean
    public ParticipantIdentity participantIdentity(@Value("${energia.coordinator-id}") String id) {
        return new ParticipantIdentity(id, ParticipantRole.COORDINATOR, "Coordinator " + id);
    }
}
