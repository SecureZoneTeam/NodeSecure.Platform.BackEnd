package com.safezone.nodesecure.platform.sensors.application.queries;

import java.util.Set;

public record GetAllPhysicalEventsQuery(Long companyId, Set<Long> warehouseIds) {
}
