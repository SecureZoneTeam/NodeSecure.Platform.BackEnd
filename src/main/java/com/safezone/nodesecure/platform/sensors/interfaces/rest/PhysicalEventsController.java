package com.safezone.nodesecure.platform.sensors.interfaces.rest;

import com.safezone.nodesecure.platform.iam.interfaces.acl.IamContextFacade;
import com.safezone.nodesecure.platform.sensors.application.commandservices.SensorCommandService;
import com.safezone.nodesecure.platform.sensors.application.queries.GetAllPhysicalEventsQuery;
import com.safezone.nodesecure.platform.sensors.application.queries.GetPhysicalEventByIdQuery;
import com.safezone.nodesecure.platform.sensors.application.queryservices.PhysicalEventQueryService;
import com.safezone.nodesecure.platform.sensors.interfaces.rest.resources.PhysicalEventResource;
import com.safezone.nodesecure.platform.sensors.interfaces.rest.resources.ReceivePhysicalEventResource;
import com.safezone.nodesecure.platform.sensors.interfaces.rest.transform.SensorCommandMapper;
import com.safezone.nodesecure.platform.sensors.interfaces.rest.transform.SensorHttpResponseMapper;
import com.safezone.nodesecure.platform.sensors.interfaces.rest.transform.SensorResourceMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(value = "/api/v1/physical-events", produces = "application/json")
@Tag(name = "Physical IoT Events", description = "Payload reception from ESP32 devices")
public class PhysicalEventsController {

    private final SensorCommandService commandService;
    private final PhysicalEventQueryService queryService;
    private final IamContextFacade iamFacade;
    private final MessageSource messages;

    public PhysicalEventsController(SensorCommandService commandService, PhysicalEventQueryService queryService,
                                    IamContextFacade iamFacade, MessageSource messages) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.iamFacade = iamFacade;
        this.messages = messages;
    }

    @Operation(summary = "List physical events of the current organization")
    @PreAuthorize("hasAuthority('iot.devices.view')")
    @GetMapping
    public ResponseEntity<List<PhysicalEventResource>> getAll() {
        List<PhysicalEventResource> resources = queryService.handle(
                        new GetAllPhysicalEventsQuery(iamFacade.requireCompanyId(), iamFacade.warehouseScope()))
                .stream()
                .map(SensorResourceMapper::toResource)
                .toList();

        return ResponseEntity.ok(resources);
    }

    @Operation(summary = "Get a physical event by id")
    @PreAuthorize("hasAuthority('iot.devices.view')")
    @GetMapping("/{id}")
    public ResponseEntity<?> getById(@PathVariable Long id) {
        return queryService.handle(new GetPhysicalEventByIdQuery(
                        id, iamFacade.requireCompanyId(), iamFacade.warehouseScope()))
                .<ResponseEntity<?>>map(event -> ResponseEntity.ok(SensorResourceMapper.toResource(event)))
                .orElseGet(() -> SensorHttpResponseMapper.notFound("physicalEvent", id, messages));
    }
    @Operation(summary = "Receive a physical event from a registered IoT sensor node",
            description = "Requires the X-Device-Api-Key header. Payload fields accept mac/state/timestamp aliases.")
    @PostMapping(consumes = "application/json")
    public ResponseEntity<?> receive(
            @Parameter(description = "Shared device integration key", required = true, name = "X-Device-Api-Key")
            @RequestHeader("X-Device-Api-Key") String ignoredHeader,
            @Valid @RequestBody ReceivePhysicalEventResource resource) {
        var command = SensorCommandMapper.toReceiveEventCommand(resource);
        return SensorHttpResponseMapper.toEventResponse(commandService.handle(command), HttpStatus.CREATED, messages);
    }
}
