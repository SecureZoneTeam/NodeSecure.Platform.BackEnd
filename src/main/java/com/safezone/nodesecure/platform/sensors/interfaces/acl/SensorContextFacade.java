package com.safezone.nodesecure.platform.sensors.interfaces.acl;

import java.util.Optional;

/** Public contract exposed to other bounded contexts without leaking sensor persistence details. */
public interface SensorContextFacade {
    boolean zoneHasRegisteredSensors(Long zoneId);

    /** Sensor nodes registered by the organization (used to check plan limits). */
    long countSensorNodes(Long companyId);

    /**
     * Zone of a physical event of the organization; empty when the event does not exist or belongs
     * to another organization (used to validate the physical event linked to a security alert).
     */
    Optional<Long> findPhysicalEventZoneId(Long physicalEventId, Long companyId);
}
