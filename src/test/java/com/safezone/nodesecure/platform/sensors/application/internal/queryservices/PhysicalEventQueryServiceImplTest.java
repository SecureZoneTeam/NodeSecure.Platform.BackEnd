package com.safezone.nodesecure.platform.sensors.application.internal.queryservices;

import com.safezone.nodesecure.platform.sensors.application.queries.GetAllPhysicalEventsQuery;
import com.safezone.nodesecure.platform.sensors.application.queries.GetPhysicalEventByIdQuery;
import com.safezone.nodesecure.platform.sensors.domain.model.aggregates.PhysicalEvent;
import com.safezone.nodesecure.platform.sensors.domain.model.valueobjects.PhysicalEventType;
import com.safezone.nodesecure.platform.sensors.domain.repositories.PhysicalEventRepository;
import com.safezone.nodesecure.platform.warehouses.interfaces.acl.WarehouseContextFacade;
import com.safezone.nodesecure.platform.warehouses.interfaces.acl.WarehouseZoneConfiguration;
import com.safezone.nodesecure.platform.warehouses.domain.model.valueobjects.WarehouseStatus;
import com.safezone.nodesecure.platform.warehouses.domain.model.valueobjects.ZoneRiskLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PhysicalEventQueryServiceImplTest {

    private PhysicalEventRepository repository;
    private WarehouseContextFacade warehouseFacade;
    private PhysicalEventQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(PhysicalEventRepository.class);
        warehouseFacade = mock(WarehouseContextFacade.class);
        service = new PhysicalEventQueryServiceImpl(repository, warehouseFacade);
    }

    @Test
    void shouldReturnAllCompanyEventsWhenWarehouseScopeIsNull() {
        when(repository.findAllByCompanyId(7L))
                .thenReturn(List.of(event(1L, 10L), event(2L, 20L)));

        List<PhysicalEvent> result = service.handle(new GetAllPhysicalEventsQuery(7L, null));

        assertEquals(List.of(1L, 2L), result.stream().map(PhysicalEvent::getId).toList());
        verify(repository).findAllByCompanyId(7L);
        verifyNoInteractions(warehouseFacade);
    }

    @Test
    void shouldFilterEventsByAssignedWarehouseZones() {
        when(repository.findAllByCompanyId(7L))
                .thenReturn(List.of(event(1L, 10L), event(2L, 20L)));
        when(warehouseFacade.findZoneIdsByWarehouseIds(Set.of(100L), 7L))
                .thenReturn(Set.of(10L));

        List<PhysicalEvent> result = service.handle(
                new GetAllPhysicalEventsQuery(7L, Set.of(100L)));

        assertEquals(List.of(1L), result.stream().map(PhysicalEvent::getId).toList());
        verify(warehouseFacade).findZoneIdsByWarehouseIds(Set.of(100L), 7L);
    }

    @Test
    void shouldReturnEmptyListWhenWarehouseScopeIsEmpty() {
        List<PhysicalEvent> result = service.handle(
                new GetAllPhysicalEventsQuery(7L, Set.of()));

        assertTrue(result.isEmpty());
        verifyNoInteractions(repository, warehouseFacade);
    }

    @Test
    void shouldReturnEventWhenItBelongsToAssignedWarehouse() {
        PhysicalEvent event = event(15L, 10L);
        when(repository.findByIdAndCompanyId(15L, 7L)).thenReturn(Optional.of(event));
        when(warehouseFacade.findZoneConfiguration(10L, 7L))
                .thenReturn(Optional.of(configuration(100L, 10L, 7L)));

        Optional<PhysicalEvent> result = service.handle(
                new GetPhysicalEventByIdQuery(15L, 7L, Set.of(100L)));

        assertTrue(result.isPresent());
        assertEquals(15L, result.get().getId());
    }

    @Test
    void shouldHideEventWhenItBelongsToAnotherWarehouse() {
        PhysicalEvent event = event(15L, 10L);
        when(repository.findByIdAndCompanyId(15L, 7L)).thenReturn(Optional.of(event));
        when(warehouseFacade.findZoneConfiguration(10L, 7L))
                .thenReturn(Optional.of(configuration(200L, 10L, 7L)));

        Optional<PhysicalEvent> result = service.handle(
                new GetPhysicalEventByIdQuery(15L, 7L, Set.of(100L)));

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEmptyWhenEventDoesNotExistForCompany() {
        when(repository.findByIdAndCompanyId(99L, 7L)).thenReturn(Optional.empty());

        Optional<PhysicalEvent> result = service.handle(
                new GetPhysicalEventByIdQuery(99L, 7L, Set.of(100L)));

        assertTrue(result.isEmpty());
        verifyNoInteractions(warehouseFacade);
    }

    private PhysicalEvent event(Long id, Long zoneId) {
        return PhysicalEvent.restore(
                id, 7L, 50L, zoneId, PhysicalEventType.DOOR_OPENED,
                Instant.parse("2026-11-30T10:00:00Z"), false);
    }

    private WarehouseZoneConfiguration configuration(Long warehouseId, Long zoneId, Long companyId) {
        return new WarehouseZoneConfiguration(
                warehouseId, zoneId, companyId,
                WarehouseStatus.ACTIVE, ZoneRiskLevel.LOW, "08:00", "18:00");
    }
}
