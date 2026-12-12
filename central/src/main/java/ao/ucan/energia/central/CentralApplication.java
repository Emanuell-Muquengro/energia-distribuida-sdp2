package ao.ucan.energia.central;

import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.events.ParticipantRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Production & Reserve Central: fonte e reserva de energia simuladas da comunidade.
 */
@SpringBootApplication(scanBasePackages = "ao.ucan.energia")
@EnableScheduling
public class CentralApplication {

    public static void main(String[] args) {
        SpringApplication.run(CentralApplication.class, args);
    }

    @Bean
    public ParticipantIdentity participantIdentity(@Value("${energia.central-id}") String id) {
        return new ParticipantIdentity(id, ParticipantRole.CENTRAL, "Production & Reserve Central");
    }
}
