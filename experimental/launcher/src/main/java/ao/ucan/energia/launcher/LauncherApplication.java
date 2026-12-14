package ao.ucan.energia.launcher;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * NODE LAUNCHER (experimental) — um pequeno ORQUESTRADOR.
 *
 * NÃO é um participante da rede de energia: não fala com o Kafka, não tem estado energético.
 * É infra-estrutura: recebe pedidos HTTP da interface e arranca/pára PROCESSOS de Consumer Nodes.
 * Cada nó criado continua a ser um processo independente, que se anuncia sozinho pelo heartbeat.
 * (Em produção este papel seria do Kubernetes / Docker.)
 */
@SpringBootApplication
public class LauncherApplication {

    public static void main(String[] args) {
        SpringApplication.run(LauncherApplication.class, args);
    }
}
