package com.safezone.nodesecure.platform.alerts.application.internal.commandservices;

import com.safezone.nodesecure.platform.alerts.application.commandservices.SecurityAlertCommandFailure;
import com.safezone.nodesecure.platform.alerts.application.commandservices.SecurityAlertCommandService;
import com.safezone.nodesecure.platform.alerts.application.commands.MarkAlertAsFalseAlarmCommand;
import com.safezone.nodesecure.platform.alerts.application.commands.RaiseSecurityAlertCommand;
import com.safezone.nodesecure.platform.alerts.application.commands.ReconcileAlertCommand;
import com.safezone.nodesecure.platform.alerts.domain.exceptions.AlertAlreadyResolvedException;
import com.safezone.nodesecure.platform.alerts.domain.model.aggregates.SecurityAlert;
import com.safezone.nodesecure.platform.alerts.domain.repositories.SecurityAlertRepository;
import com.safezone.nodesecure.platform.sensors.domain.repositories.PhysicalEventRepository;
import com.safezone.nodesecure.platform.shared.application.result.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.function.Consumer;

@Service
public class SecurityAlertCommandServiceImpl implements SecurityAlertCommandService {
    private static final Logger LOGGER = LoggerFactory.getLogger(SecurityAlertCommandServiceImpl.class);

    private final SecurityAlertRepository repository;
    private final PhysicalEventRepository physicalEventRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public SecurityAlertCommandServiceImpl(SecurityAlertRepository repository,
                                           PhysicalEventRepository physicalEventRepository,
                                           ApplicationEventPublisher eventPublisher,
                                           Clock clock) {
        this.repository = repository;
        this.physicalEventRepository = physicalEventRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Result<SecurityAlert, SecurityAlertCommandFailure> handle(RaiseSecurityAlertCommand command) {
        var alert = SecurityAlert.raise(command.warehouseId(), command.zoneId(), command.physicalEventId(),
                command.alertType(), command.severity(), command.message(), clock.instant());
        return saveAndPublish(alert);
    }

    @Override
    @Transactional
    public Result<SecurityAlert, SecurityAlertCommandFailure> handle(MarkAlertAsFalseAlarmCommand command) {
        return resolve(command.alertId(),
                alert -> alert.markAsFalseAlarm(command.justification(), command.resolvedBy(), clock.instant()));
    }

    @Override
    @Transactional
    public Result<SecurityAlert, SecurityAlertCommandFailure> handle(ReconcileAlertCommand command) {
        var found = repository.findByIdForUpdate(command.alertId());
        if (found.isEmpty())
            return Result.failure(new SecurityAlertCommandFailure.NotFound(command.alertId()));

        var alert = found.get();
        // Only the caller's own physical event is ever read or updated. A link that does not resolve inside
        // the organization (an event of another tenant or one that no longer exists, created before the
        // link was validated) does not block closing the organization's own alert: the alert is reconciled
        // and that foreign event is left untouched.
        var physicalEvent = alert.getPhysicalEventId() == null
                ? null
                : physicalEventRepository.findByIdAndCompanyId(
                        alert.getPhysicalEventId(), command.companyId()).orElse(null);
        if (alert.getPhysicalEventId() != null && physicalEvent == null)
            LOGGER.warn("Alert {} links physical event {} that is not part of organization {}; it is not updated.",
                    alert.getId(), alert.getPhysicalEventId(), command.companyId());

        try {
            alert.reconcile(command.justification(), command.resolvedBy(), clock.instant());
        } catch (AlertAlreadyResolvedException e) {
            return Result.failure(new SecurityAlertCommandFailure.AlreadyResolved(e.getAlertId(), e.getStatus()));
        }

        if (physicalEvent != null && !physicalEvent.isReconciled())
            physicalEventRepository.save(physicalEvent.markAsReconciled());

        return saveAndPublish(alert);
    }

    private Result<SecurityAlert, SecurityAlertCommandFailure> resolve(
            Long alertId, Consumer<SecurityAlert> closeAction) {
        // The alert row is locked so two people cannot close the same alert at the same time.
        var found = repository.findByIdForUpdate(alertId);
        if (found.isEmpty())
            return Result.failure(new SecurityAlertCommandFailure.NotFound(alertId));

        var alert = found.get();
        try {
            closeAction.accept(alert);
        } catch (AlertAlreadyResolvedException e) {
            return Result.failure(new SecurityAlertCommandFailure.AlreadyResolved(e.getAlertId(), e.getStatus()));
        }

        return saveAndPublish(alert);
    }

    private Result<SecurityAlert, SecurityAlertCommandFailure> saveAndPublish(SecurityAlert alert) {
        // Events are pulled before saving: the saved instance is rebuilt from the database and carries none.
        var events = alert.pullDomainEvents();
        var saved = repository.save(alert);
        events.forEach(eventPublisher::publishEvent);
        return Result.success(saved);
    }
}
