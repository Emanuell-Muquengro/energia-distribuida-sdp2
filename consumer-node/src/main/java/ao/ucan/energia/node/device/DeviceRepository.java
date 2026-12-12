package ao.ucan.energia.node.device;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data gera a implementação (findAll, save, findById, deleteById...). */
public interface DeviceRepository extends JpaRepository<Device, Long> {
}
