package ao.ucan.energia.contracts.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Cria os tópicos no arranque (se ainda não existirem).
 * Qualquer processo que arranque primeiro garante que os tópicos existem.
 * Replicação 1 porque temos um único broker (ambiente de demonstração).
 */
@Configuration
public class KafkaTopicsConfig {

    @Bean
    public NewTopic nodeStateTopic() {
        return TopicBuilder.name(Topics.NODE_STATE).partitions(Topics.PARTITIONS).replicas(1).build();
    }

    @Bean
    public NewTopic marketTopic() {
        return TopicBuilder.name(Topics.MARKET).partitions(Topics.PARTITIONS).replicas(1).build();
    }

    @Bean
    public NewTopic allocationsTopic() {
        return TopicBuilder.name(Topics.ALLOCATIONS).partitions(Topics.PARTITIONS).replicas(1).build();
    }

    @Bean
    public NewTopic nodeStatusTopic() {
        return TopicBuilder.name(Topics.NODE_STATUS).partitions(Topics.PARTITIONS).replicas(1).build();
    }
}
