package com.safezone.nodesecure.platform.sensors.application.queries;

import java.util.Set;

public record GetPhysicalEventByIdQuery(Long id, Long companyId, Set<Long> warehouseIds) {
}
