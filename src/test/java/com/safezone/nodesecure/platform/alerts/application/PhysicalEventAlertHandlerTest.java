package com.safezone.nodesecure.platform.alerts.application;

import com.safezone.nodesecure.platform.alerts.application.commands.RaiseSecurityAlertCommand;
import com.safezone.nodesecure.platform.alerts.application.commandservices.SecurityAlertCommandService;
import com.safezone.nodesecure.platform.alerts.application.internal.eventhandlers.PhysicalEventAlertHandler;
import com.safezone.nodesecure.platform.alerts.domain.model.valueobjects.AlertType;
import com.safezone.nodesecure.platform.inventory.domain.repositories.StockMovementRepository;
import com.safezone.nodesecure.platform.sensors.domain.model.events.PhysicalEventReceivedEvent;
import com.safezone.nodesecure.platform.sensors.domain.model.valueobjects.PhysicalEventType;
import com.safezone.nodesecure.platform.warehouses.domain.model.valueobjects.WarehouseStatus;
import com.safezone.nodesecure.platform.warehouses.domain.model.valueobjects.ZoneRiskLevel;
import com.safezone.nodesecure.platform.warehouses.interfaces.acl.WarehouseContextFacade;
import com.safezone.nodesecure.platform.warehouses.interfaces.acl.WarehouseZoneConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PhysicalEventAlertHandlerTest {

    private static final Instant DOOR_OPENED_AT = Instant.parse("2026-11-30T10:00:00Z");

    private SecurityAlertCommandService alertService;
    private WarehouseContextFacade warehouseFacade;
    private StockMovementRepository stockMovementRepository;
    private PhysicalEventAlertHandler handler;

    @BeforeEach
    void setUp() {
        alertService = mock(SecurityAlertCommandService.class);
        warehouseFacade = mock(WarehouseContextFacade.class);
        stockMovementRepository = mock(StockMovementRepository.class);
        handler = new PhysicalEventAlertHandler(
                alertService, warehouseFacade, stockMovementRepository, Duration.ofMinutes(5));
    }

    @Test
    void shouldRaiseNodeDisconnectionAlertWithPersistedEventId() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.of(configuration("08:00", "18:00")));

        handler.on(event(PhysicalEventType.NODE_DISCONNECTED, "2026-11-30T10:00:00Z"));

        ArgumentCaptor<RaiseSecurityAlertCommand> captor =
                ArgumentCaptor.forClass(RaiseSecurityAlertCommand.class);
        verify(alertService).handle(captor.capture());

        assertEquals(90L, captor.getValue().warehouseId());
        assertEquals(9L, captor.getValue().zoneId());
        assertEquals(31L, captor.getValue().physicalEventId());
        assertEquals(AlertType.NODE_DISCONNECTION, captor.getValue().alertType());
        verifyNoInteractions(stockMovementRepository);
    }

    @Test
    void shouldRaiseUnauthorizedAccessAndDiscrepancyOutsideShiftWithoutMovement() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.of(configuration("08:00", "18:00")));
        when(stockMovementRepository.existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
                4L, 90L, Instant.parse("2026-11-30T09:55:00Z"), DOOR_OPENED_AT))
                .thenReturn(false);

        handler.on(event(PhysicalEventType.DOOR_OPENED, "2026-11-30T22:00:00Z"));

        ArgumentCaptor<RaiseSecurityAlertCommand> captor =
                ArgumentCaptor.forClass(RaiseSecurityAlertCommand.class);
        verify(alertService, times(2)).handle(captor.capture());

        Set<AlertType> types = captor.getAllValues().stream()
                .map(RaiseSecurityAlertCommand::alertType)
                .collect(Collectors.toSet());

        assertEquals(Set.of(AlertType.UNAUTHORIZED_ACCESS, AlertType.DISCREPANCY), types);
    }

    @Test
    void shouldRaiseDiscrepancyInsideShiftWhenNoRecentMovementExists() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.of(configuration("08:00", "18:00")));
        when(stockMovementRepository.existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
                4L, 90L, Instant.parse("2026-11-30T09:55:00Z"), DOOR_OPENED_AT))
                .thenReturn(false);

        handler.on(event(PhysicalEventType.DOOR_OPENED, "2026-11-30T10:00:00Z"));

        ArgumentCaptor<RaiseSecurityAlertCommand> captor =
                ArgumentCaptor.forClass(RaiseSecurityAlertCommand.class);
        verify(alertService).handle(captor.capture());

        assertEquals(AlertType.DISCREPANCY, captor.getValue().alertType());
        assertEquals(31L, captor.getValue().physicalEventId());
    }

    @Test
    void shouldNotRaiseDiscrepancyWhenRecentMovementExists() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.of(configuration("08:00", "18:00")));
        when(stockMovementRepository.existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
                4L, 90L, Instant.parse("2026-11-30T09:55:00Z"), DOOR_OPENED_AT))
                .thenReturn(true);

        handler.on(event(PhysicalEventType.DOOR_OPENED, "2026-11-30T10:00:00Z"));

        verifyNoInteractions(alertService);
        verify(stockMovementRepository).existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
                4L, 90L, Instant.parse("2026-11-30T09:55:00Z"), DOOR_OPENED_AT);
    }

    @Test
    void shouldRaiseUnauthorizedAccessEvenWhenRecentMovementExists() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.of(configuration("08:00", "18:00")));
        when(stockMovementRepository.existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
                4L, 90L, Instant.parse("2026-11-30T21:55:00Z"),
                Instant.parse("2026-11-30T22:00:00Z")))
                .thenReturn(true);

        handler.on(event(PhysicalEventType.DOOR_OPENED, "2026-11-30T22:00:00Z"));

        ArgumentCaptor<RaiseSecurityAlertCommand> captor =
                ArgumentCaptor.forClass(RaiseSecurityAlertCommand.class);
        verify(alertService).handle(captor.capture());
        assertEquals(AlertType.UNAUTHORIZED_ACCESS, captor.getValue().alertType());
    }

    @Test
    void shouldNotRaiseAlertForDoorClosed() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.of(configuration("08:00", "18:00")));

        handler.on(event(PhysicalEventType.DOOR_CLOSED, "2026-11-30T22:00:00Z"));

        verifyNoInteractions(alertService);
        verifyNoInteractions(stockMovementRepository);
    }

    @Test
    void shouldNotRaiseAlertWhenZoneDoesNotBelongToCompany() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.empty());

        handler.on(event(PhysicalEventType.NODE_DISCONNECTED, "2026-11-30T10:00:00Z"));

        verifyNoInteractions(alertService);
        verifyNoInteractions(stockMovementRepository);
    }

    @Test
    void shouldSupportOvernightOperatingShifts() {
        when(warehouseFacade.findZoneConfiguration(9L, 4L))
                .thenReturn(Optional.of(configuration("20:00", "06:00")));
        when(stockMovementRepository.existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
                4L, 90L, Instant.parse("2026-11-30T22:55:00Z"),
                Instant.parse("2026-11-30T23:00:00Z")))
                .thenReturn(true);

        handler.on(event(PhysicalEventType.DOOR_OPENED, "2026-11-30T23:00:00Z"));

        verifyNoInteractions(alertService);
    }

    private PhysicalEventReceivedEvent event(PhysicalEventType type, String occurredAt) {
        return new PhysicalEventReceivedEvent(
                31L, 4L, 3L, 9L, type, Instant.parse(occurredAt));
    }

    private WarehouseZoneConfiguration configuration(String start, String end) {
        return new WarehouseZoneConfiguration(
                90L, 9L, 4L, WarehouseStatus.ACTIVE, ZoneRiskLevel.LOW, start, end);
    }
}
