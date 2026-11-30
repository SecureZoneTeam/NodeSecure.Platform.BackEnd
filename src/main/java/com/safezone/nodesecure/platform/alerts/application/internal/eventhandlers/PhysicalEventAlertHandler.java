package com.safezone.nodesecure.platform.alerts.application.internal.eventhandlers;

import com.safezone.nodesecure.platform.alerts.application.commands.RaiseSecurityAlertCommand;
import com.safezone.nodesecure.platform.alerts.application.commandservices.SecurityAlertCommandService;
import com.safezone.nodesecure.platform.alerts.domain.model.valueobjects.AlertType;
import com.safezone.nodesecure.platform.inventory.domain.repositories.StockMovementRepository;
import com.safezone.nodesecure.platform.sensors.domain.model.events.PhysicalEventReceivedEvent;
import com.safezone.nodesecure.platform.sensors.domain.model.valueobjects.PhysicalEventType;
import com.safezone.nodesecure.platform.warehouses.domain.model.valueobjects.OperatingShift;
import com.safezone.nodesecure.platform.warehouses.interfaces.acl.WarehouseContextFacade;
import com.safezone.nodesecure.platform.warehouses.interfaces.acl.WarehouseZoneConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneOffset;

@Component
public class PhysicalEventAlertHandler {

    private final SecurityAlertCommandService alertService;
    private final WarehouseContextFacade warehouseFacade;
    private final StockMovementRepository stockMovementRepository;
    private final Duration movementCorrelationWindow;

    public PhysicalEventAlertHandler(
            SecurityAlertCommandService alertService,
            WarehouseContextFacade warehouseFacade,
            StockMovementRepository stockMovementRepository,
            @Value("${nodesecure.alerts.movement-correlation-window:PT5M}") Duration movementCorrelationWindow) {
        if (movementCorrelationWindow == null
                || movementCorrelationWindow.isZero()
                || movementCorrelationWindow.isNegative()) {
            throw new IllegalArgumentException("alerts.error.movementCorrelationWindow.invalid");
        }
        this.alertService = alertService;
        this.warehouseFacade = warehouseFacade;
        this.stockMovementRepository = stockMovementRepository;
        this.movementCorrelationWindow = movementCorrelationWindow;
    }

    @EventListener
    public void on(PhysicalEventReceivedEvent event) {
        var configuration = warehouseFacade.findZoneConfiguration(event.zoneId(), event.companyId());
        if (configuration.isEmpty()) {
            return;
        }

        WarehouseZoneConfiguration zone = configuration.get();

        if (event.eventType() == PhysicalEventType.NODE_DISCONNECTED) {
            raise(event, zone, AlertType.NODE_DISCONNECTION,
                    "Sensor node " + event.sensorNodeId() + " disconnected.");
            return;
        }

        if (event.eventType() != PhysicalEventType.DOOR_OPENED) {
            return;
        }

        if (isOutsideOperatingShift(event, zone)) {
            LocalTime utcTime = LocalTime.ofInstant(event.occurredAt(), ZoneOffset.UTC);
            raise(event, zone, AlertType.UNAUTHORIZED_ACCESS,
                    "Door opened at " + utcTime + " UTC, outside operating shift "
                            + zone.openingShiftStart() + "-" + zone.openingShiftEnd()
                            + " UTC (sensor node " + event.sensorNodeId() + ").");
        }

        var movementWindowStart = event.occurredAt().minus(movementCorrelationWindow);
        boolean hasRecentMovement =
                stockMovementRepository.existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
                        event.companyId(), zone.warehouseId(), movementWindowStart, event.occurredAt());

        if (!hasRecentMovement) {
            raise(event, zone, AlertType.DISCREPANCY,
                    "Door opened without a stock movement registered in the previous "
                            + movementCorrelationWindow.toMinutes() + " minutes"
                            + " (sensor node " + event.sensorNodeId() + ").");
        }
    }

    private boolean isOutsideOperatingShift(PhysicalEventReceivedEvent event,
                                             WarehouseZoneConfiguration zone) {
        OperatingShift shift = OperatingShift.from(
                zone.openingShiftStart(), zone.openingShiftEnd());

        LocalTime utcTime = LocalTime.ofInstant(event.occurredAt(), ZoneOffset.UTC);

        boolean insideShift = shift.start().isBefore(shift.end())
                ? !utcTime.isBefore(shift.start()) && utcTime.isBefore(shift.end())
                : !utcTime.isBefore(shift.start()) || utcTime.isBefore(shift.end());

        return !insideShift;
    }

    private void raise(PhysicalEventReceivedEvent event, WarehouseZoneConfiguration zone,
                       AlertType type, String message) {
        alertService.handle(new RaiseSecurityAlertCommand(
                zone.warehouseId(), event.zoneId(), event.physicalEventId(),
                type, null, message));
    }
}
