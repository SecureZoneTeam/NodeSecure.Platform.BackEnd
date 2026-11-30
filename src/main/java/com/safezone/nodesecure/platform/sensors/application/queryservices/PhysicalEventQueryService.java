package com.safezone.nodesecure.platform.sensors.application.queryservices;

import com.safezone.nodesecure.platform.sensors.application.queries.GetAllPhysicalEventsQuery;
import com.safezone.nodesecure.platform.sensors.application.queries.GetPhysicalEventByIdQuery;
import com.safezone.nodesecure.platform.sensors.domain.model.aggregates.PhysicalEvent;

import java.util.List;
import java.util.Optional;

public interface PhysicalEventQueryService {
    List<PhysicalEvent> handle(GetAllPhysicalEventsQuery query);
    Optional<PhysicalEvent> handle(GetPhysicalEventByIdQuery query);
}
