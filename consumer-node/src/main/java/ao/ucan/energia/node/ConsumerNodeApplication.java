package ao.ucan.energia.node;

import ao.ucan.energia.contracts.events.ParticipantIdentity;
import ao.ucan.energia.contracts.events.ParticipantRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Consumer Node: unidade independente (residência, escola, ...).
 * O MESMO JAR corre várias vezes com NODE_ID diferentes → adicionar nós não exige mexer em código.
 *
 * scanBasePackages = "ao.ucan.energia" para o Spring encontrar também
 * os componentes do módulo contracts (EventPublisher, EventGuard, ...).
 */
@SpringBootApplication(scanBasePackages = "ao.ucan.energia")
@EnableScheduling
public class ConsumerNodeApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConsumerNodeApplication.class, args);
    }

    @Bean
    public ParticipantIdentity participantIdentity(@Value("${energia.node-id}") String id,
                                                   @Value("${energia.node-name}") String name) {
        return new ParticipantIdentity(id, ParticipantRole.CONSUMER_NODE, name);
    }
}
