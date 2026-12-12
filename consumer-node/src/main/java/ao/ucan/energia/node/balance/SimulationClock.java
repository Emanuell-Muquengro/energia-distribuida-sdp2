package ao.ucan.energia.node.balance;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalTime;

/**
 * "Que horas são?" para efeitos de perfil de utilização.
 * Por defeito usa a hora real; para demonstrações podemos fixar uma hora simulada
 * (ex.: 20h para mostrar a TV a ligar, ou 3h da manhã sem sol).
 *
 * Nota de sistemas distribuídos: cada nó tem o seu relógio. Num sistema real seria
 * preciso sincronizá-los (NTP) ou o Coordinator teria de anunciar o intervalo actual.
 */
@Component
public class SimulationClock {

    private final double intervalHours;
    private volatile Integer overrideHour; // null = hora real

    public SimulationClock(@Value("${energia.interval-hours:1.0}") double intervalHours) {
        this.intervalHours = intervalHours;
    }

    public int currentHour() {
        Integer fixed = overrideHour;
        return fixed != null ? fixed : LocalTime.now().getHour();
    }

    public double intervalHours() {
        return intervalHours;
    }

    public boolean isSimulated() {
        return overrideHour != null;
    }

    public void setHour(Integer hour) {
        if (hour != null && (hour < 0 || hour > 23)) {
            throw new IllegalArgumentException("A hora tem de estar entre 0 e 23");
        }
        this.overrideHour = hour;
    }
}
