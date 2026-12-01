package com.safezone.nodesecure.platform.alerts.application;

import com.safezone.nodesecure.platform.alerts.application.commandservices.SecurityAlertCommandFailure;
import com.safezone.nodesecure.platform.alerts.application.commands.MarkAlertAsFalseAlarmCommand;
import com.safezone.nodesecure.platform.alerts.application.commands.RaiseSecurityAlertCommand;
import com.safezone.nodesecure.platform.alerts.application.commands.ReconcileAlertCommand;
import com.safezone.nodesecure.platform.alerts.application.internal.commandservices.SecurityAlertCommandServiceImpl;
import com.safezone.nodesecure.platform.alerts.domain.model.aggregates.SecurityAlert;
import com.safezone.nodesecure.platform.alerts.domain.model.valueobjects.AlertSeverity;
import com.safezone.nodesecure.platform.alerts.domain.model.valueobjects.AlertStatus;
import com.safezone.nodesecure.platform.alerts.domain.model.valueobjects.AlertType;
import com.safezone.nodesecure.platform.alerts.domain.repositories.SecurityAlertRepository;
import com.safezone.nodesecure.platform.sensors.domain.model.aggregates.PhysicalEvent;
import com.safezone.nodesecure.platform.sensors.domain.model.valueobjects.PhysicalEventType;
import com.safezone.nodesecure.platform.sensors.domain.repositories.PhysicalEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class SecurityAlertCommandServiceImplTest {
    private static final Instant NOW = Instant.parse("2026-11-11T10:00:00Z");

    private final Map<Long, SecurityAlert> alerts = new HashMap<>();
    private final Map<Long, PhysicalEvent> physicalEvents = new HashMap<>();
    private final List<Object> publishedEvents = new ArrayList<>();
    private SecurityAlertCommandServiceImpl service;

    @BeforeEach
    void setUp() {
        alerts.clear();
        physicalEvents.clear();
        publishedEvents.clear();

        physicalEvents.put(2L, PhysicalEvent.restore(
                2L, 1L, 5L, 3L, PhysicalEventType.DOOR_OPENED, NOW, false));

        SecurityAlertRepository repository = new SecurityAlertRepository() {
            public SecurityAlert save(SecurityAlert alert) {
                var id = alert.getId() != null ? alert.getId() : (long) alerts.size() + 1;
                var saved = SecurityAlert.rehydrate(id, alert.getWarehouseId(), alert.getZoneId(),
                        alert.getPhysicalEventId(), alert.getAlertType(), alert.getSeverity(), alert.getStatus(),
                        alert.getMessage(), alert.getRaisedAt(), alert.getJustification(), alert.getResolvedAt(),
                        alert.getResolvedBy());
                alerts.put(id, saved);
                return saved;
            }

            public Optional<SecurityAlert> findById(Long id) {
                return Optional.ofNullable(alerts.get(id));
            }

            public Optional<SecurityAlert> findByIdForUpdate(Long id) {
                return findById(id);
            }

            public List<SecurityAlert> findAll(AlertStatus status, AlertSeverity severity, Long warehouseId,
                                               Collection<Long> allowedWarehouseIds) {
                return List.copyOf(alerts.values());
            }
        };

        PhysicalEventRepository physicalEventRepository = new PhysicalEventRepository() {
            public PhysicalEvent save(PhysicalEvent event) {
                physicalEvents.put(event.getId(), event);
                return event;
            }

            public List<PhysicalEvent> findAllByCompanyId(Long companyId) {
                return physicalEvents.values().stream()
                        .filter(event -> Objects.equals(event.getCompanyId(), companyId))
                        .toList();
            }

            public Optional<PhysicalEvent> findByIdAndCompanyId(Long id, Long companyId) {
                return Optional.ofNullable(physicalEvents.get(id))
                        .filter(event -> Objects.equals(event.getCompanyId(), companyId));
            }

            public boolean existsBySensorNodeId(Long sensorNodeId) {
                return physicalEvents.values().stream()
                        .anyMatch(event -> Objects.equals(event.getSensorNodeId(), sensorNodeId));
            }
        };

        service = new SecurityAlertCommandServiceImpl(
                repository, physicalEventRepository, publishedEvents::add, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Long raise() {
        return service.handle(new RaiseSecurityAlertCommand(
                1L, 3L, 2L, AlertType.UNAUTHORIZED_ACCESS, null, "Access out of shift"))
                .success().orElseThrow().getId();
    }

    @Test
    void raiseCreatesOpenCriticalAlertAndPublishesEvent() {
        var id = raise();
        var alert = alerts.get(id);
        assertEquals(AlertStatus.OPEN, alert.getStatus());
        assertEquals(AlertSeverity.CRITICAL, alert.getSeverity());
        assertEquals(NOW, alert.getRaisedAt());
        assertEquals(1, publishedEvents.size());
        assertFalse(physicalEvents.get(2L).isReconciled());
    }

    @Test
    void falseAlarmClosesAlertWithoutReconcilingPhysicalEvent() {
        var id = raise();
        publishedEvents.clear();

        var result = service.handle(
                new MarkAlertAsFalseAlarmCommand(id, "Autorizado verbalmente", "lanahua"));

        assertEquals(AlertStatus.FALSE_ALARM, result.success().orElseThrow().getStatus());
        assertEquals(1, publishedEvents.size());
        assertFalse(physicalEvents.get(2L).isReconciled());
    }

    @Test
    void falseAlarmWithoutJustificationIsRejected() {
        var id = raise();
        assertThrows(IllegalArgumentException.class,
                () -> service.handle(new MarkAlertAsFalseAlarmCommand(id, null, "lanahua")));
        assertEquals(AlertStatus.OPEN, alerts.get(id).getStatus());
    }

    @Test
    void reconciliationMarksAlertAndPhysicalEvent() {
        var id = raise();
        publishedEvents.clear();

        var result = service.handle(new ReconcileAlertCommand(id, null, "lanahua", 1L));

        assertEquals(AlertStatus.RECONCILED, result.success().orElseThrow().getStatus());
        assertTrue(physicalEvents.get(2L).isReconciled());
        assertEquals(1, publishedEvents.size());
    }

    @Test
    void reconciliationNeverTouchesAPhysicalEventOfAnotherCompany() {
        // The alert links event 2 of company 1 but is reconciled by company 999 (legacy link created
        // before the link was validated): the alert closes, the foreign event is left untouched.
        var id = raise();
        publishedEvents.clear();

        var result = service.handle(new ReconcileAlertCommand(id, "Conteo físico correcto", "owner", 999L));

        assertEquals(AlertStatus.RECONCILED, result.success().orElseThrow().getStatus());
        assertEquals(AlertStatus.RECONCILED, alerts.get(id).getStatus());
        assertEquals("Conteo físico correcto", alerts.get(id).getJustification());
        assertFalse(physicalEvents.get(2L).isReconciled());
        assertEquals(1, publishedEvents.size());
    }

    @Test
    void reconciliationOfAnAlertWithoutPhysicalEventAcceptsEmptyJustification() {
        var id = service.handle(new RaiseSecurityAlertCommand(
                        1L, 3L, null, AlertType.NODE_DISCONNECTION, null, "Node lost"))
                .success().orElseThrow().getId();

        var result = service.handle(new ReconcileAlertCommand(id, null, "owner", 1L));

        assertEquals(AlertStatus.RECONCILED, result.success().orElseThrow().getStatus());
        assertFalse(physicalEvents.get(2L).isReconciled());
    }

    @Test
    void closingTwiceReturnsAlreadyResolved() {
        var id = raise();
        service.handle(new ReconcileAlertCommand(id, null, "lanahua", 1L));

        var second = service.handle(
                new MarkAlertAsFalseAlarmCommand(id, "Otro intento de cierre", "lanahua"));

        assertInstanceOf(SecurityAlertCommandFailure.AlreadyResolved.class, second.failure().orElseThrow());
        assertTrue(physicalEvents.get(2L).isReconciled());
    }

    @Test
    void unknownAlertReturnsNotFound() {
        var result = service.handle(new ReconcileAlertCommand(99L, null, "lanahua", 1L));
        assertInstanceOf(SecurityAlertCommandFailure.NotFound.class, result.failure().orElseThrow());
    }
}
