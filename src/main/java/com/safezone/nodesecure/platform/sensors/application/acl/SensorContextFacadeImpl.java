package com.safezone.nodesecure.platform.sensors.application.acl;

import com.safezone.nodesecure.platform.sensors.domain.model.aggregates.PhysicalEvent;
import com.safezone.nodesecure.platform.sensors.domain.repositories.PhysicalEventRepository;
import com.safezone.nodesecure.platform.sensors.domain.repositories.SensorNodeRepository;
import com.safezone.nodesecure.platform.sensors.interfaces.acl.SensorContextFacade;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Component
public class SensorContextFacadeImpl implements SensorContextFacade {

    private final SensorNodeRepository repository;
    private final PhysicalEventRepository physicalEventRepository;

    public SensorContextFacadeImpl(SensorNodeRepository repository, PhysicalEventRepository physicalEventRepository) {
        this.repository = repository;
        this.physicalEventRepository = physicalEventRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean zoneHasRegisteredSensors(Long zoneId) {
        return zoneId != null && repository.existsByZoneId(zoneId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countSensorNodes(Long companyId) {
        return companyId == null ? 0 : repository.findAllByCompanyId(companyId).size();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findPhysicalEventZoneId(Long physicalEventId, Long companyId) {
        if (physicalEventId == null || companyId == null) {
            return Optional.empty();
        }
        return physicalEventRepository.findByIdAndCompanyId(physicalEventId, companyId).map(PhysicalEvent::getZoneId);
    }
}
