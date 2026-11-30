package com.safezone.nodesecure.platform.sensors.application.internal.queryservices;

import com.safezone.nodesecure.platform.sensors.application.queries.GetAllPhysicalEventsQuery;
import com.safezone.nodesecure.platform.sensors.application.queries.GetPhysicalEventByIdQuery;
import com.safezone.nodesecure.platform.sensors.application.queryservices.PhysicalEventQueryService;
import com.safezone.nodesecure.platform.sensors.domain.model.aggregates.PhysicalEvent;
import com.safezone.nodesecure.platform.sensors.domain.repositories.PhysicalEventRepository;
import com.safezone.nodesecure.platform.warehouses.interfaces.acl.WarehouseContextFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class PhysicalEventQueryServiceImpl implements PhysicalEventQueryService {

    private final PhysicalEventRepository repository;
    private final WarehouseContextFacade warehouseFacade;

    public PhysicalEventQueryServiceImpl(PhysicalEventRepository repository,
                                         WarehouseContextFacade warehouseFacade) {
        this.repository = repository;
        this.warehouseFacade = warehouseFacade;
    }

    @Override
    public List<PhysicalEvent> handle(GetAllPhysicalEventsQuery query) {
        if (query.warehouseIds() != null && query.warehouseIds().isEmpty()) {
            return List.of();
        }

        Set<Long> assignedZoneIds = query.warehouseIds() == null
                ? null
                : warehouseFacade.findZoneIdsByWarehouseIds(query.warehouseIds(), query.companyId());

        return repository.findAllByCompanyId(query.companyId()).stream()
                .filter(event -> assignedZoneIds == null || assignedZoneIds.contains(event.getZoneId()))
                .toList();
    }

    @Override
    public Optional<PhysicalEvent> handle(GetPhysicalEventByIdQuery query) {
        return repository.findByIdAndCompanyId(query.id(), query.companyId())
                .filter(event -> belongsToWarehouse(event, query));
    }

    private boolean belongsToWarehouse(PhysicalEvent event, GetPhysicalEventByIdQuery query) {
        if (query.warehouseIds() == null) {
            return true;
        }

        if (query.warehouseIds().isEmpty()) {
            return false;
        }

        return warehouseFacade.findZoneConfiguration(event.getZoneId(), query.companyId())
                .map(configuration -> query.warehouseIds().contains(configuration.warehouseId()))
                .orElse(false);
    }
}
