package ao.ucan.energia.node.device;

import jakarta.persistence.*;

/**
 * Um dispositivo do nó. Usamos UMA tabela para os três tipos:
 * os campos que não se aplicam ao tipo ficam a null.
 * (Alternativa: herança JPA com 3 subclasses — mais "pura", mas mais complexa.)
 *
 * Unidades: kW = POTÊNCIA (ritmo), kWh = ENERGIA (quantidade acumulada).
 */
@Entity
@Table(name = "devices")
public class Device {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeviceType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeviceStatus status = DeviceStatus.ACTIVE;

    // ---------- CONSUMO ----------
    private Double powerKw;     // potência nominal
    private Integer priority;   // 1 = mais importante ... 5 = menos importante
    private Integer startHour;  // perfil de utilização: das startHour...
    private Integer endHour;    // ...às endHour (0-24). start == end → o dia todo
    private Double dutyCycle;   // fracção do tempo em que realmente consome (frigorífico ≈ 0.5)

    // ---------- PRODUÇÃO ----------
    private Double capacityKw;          // capacidade nominal
    private Double currentProductionKw; // produção actual (ex.: painel com nuvens produz menos)

    // ---------- ARMAZENAMENTO ----------
    private Double capacityKwh;    // energia máxima armazenável
    private Double storedKwh;      // estado de carga actual
    private Double minReserveKwh;  // reserva que nunca é disponibilizada
    private Double maxChargeKw;    // potência máxima de carregamento
    private Double maxDischargeKw; // potência máxima de descarregamento

    protected Device() {
        // exigido pelo JPA
    }

    public Device(String name, DeviceType type) {
        this.name = name;
        this.type = type;
    }

    public boolean isActive() {
        return status == DeviceStatus.ACTIVE;
    }

    /** O perfil de utilização diz que este dispositivo consome nesta hora? */
    public boolean consumesAt(int hour) {
        int start = startHour == null ? 0 : startHour;
        int end = endHour == null ? 24 : endHour;
        if (start == end || (start == 0 && end == 24)) {
            return true;                        // o dia todo
        }
        if (start < end) {
            return hour >= start && hour < end; // ex.: 8 → 17
        }
        return hour >= start || hour < end;     // atravessa a meia-noite, ex.: 20 → 6
    }

    // ---------- getters / setters ----------
    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public DeviceType getType() { return type; }
    public DeviceStatus getStatus() { return status; }
    public void setStatus(DeviceStatus status) { this.status = status; }

    public Double getPowerKw() { return powerKw; }
    public void setPowerKw(Double powerKw) { this.powerKw = powerKw; }
    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }
    public Integer getStartHour() { return startHour; }
    public void setStartHour(Integer startHour) { this.startHour = startHour; }
    public Integer getEndHour() { return endHour; }
    public void setEndHour(Integer endHour) { this.endHour = endHour; }
    public Double getDutyCycle() { return dutyCycle; }
    public void setDutyCycle(Double dutyCycle) { this.dutyCycle = dutyCycle; }

    public Double getCapacityKw() { return capacityKw; }
    public void setCapacityKw(Double capacityKw) { this.capacityKw = capacityKw; }
    public Double getCurrentProductionKw() { return currentProductionKw; }
    public void setCurrentProductionKw(Double currentProductionKw) { this.currentProductionKw = currentProductionKw; }

    public Double getCapacityKwh() { return capacityKwh; }
    public void setCapacityKwh(Double capacityKwh) { this.capacityKwh = capacityKwh; }
    public Double getStoredKwh() { return storedKwh; }
    public void setStoredKwh(Double storedKwh) { this.storedKwh = storedKwh; }
    public Double getMinReserveKwh() { return minReserveKwh; }
    public void setMinReserveKwh(Double minReserveKwh) { this.minReserveKwh = minReserveKwh; }
    public Double getMaxChargeKw() { return maxChargeKw; }
    public void setMaxChargeKw(Double maxChargeKw) { this.maxChargeKw = maxChargeKw; }
    public Double getMaxDischargeKw() { return maxDischargeKw; }
    public void setMaxDischargeKw(Double maxDischargeKw) { this.maxDischargeKw = maxDischargeKw; }
}
