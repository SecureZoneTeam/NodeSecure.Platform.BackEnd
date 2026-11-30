package com.safezone.nodesecure.platform.sensors.infrastructure.persistence.jpa.adapters;

import com.safezone.nodesecure.platform.sensors.domain.model.aggregates.PhysicalEvent;
import com.safezone.nodesecure.platform.sensors.domain.model.valueobjects.PhysicalEventType;
import com.safezone.nodesecure.platform.sensors.infrastructure.persistence.jpa.entities.PhysicalEventJpaEntity;
import com.safezone.nodesecure.platform.sensors.infrastructure.persistence.jpa.mappers.PhysicalEventPersistenceMapper;
import com.safezone.nodesecure.platform.sensors.infrastructure.persistence.jpa.repositories.PhysicalEventJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PhysicalEventRepositoryAdapterTest {

    private PhysicalEventJpaRepository jpa;
    private PhysicalEventRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        jpa = mock(PhysicalEventJpaRepository.class);
        adapter = new PhysicalEventRepositoryAdapter(jpa, new PhysicalEventPersistenceMapper());
    }

    @Test
    void findsEventByIdAndCompanyAndMapsAllFields() {
        Instant occurredAt = Instant.parse("2026-11-30T10:00:00Z");

        PhysicalEventJpaEntity entity = new PhysicalEventJpaEntity();
        entity.setId(51L);
        entity.setCompanyId(7L);
        entity.setSensorNodeId(13L);
        entity.setZoneId(21L);
        entity.setEventType(PhysicalEventType.DOOR_OPENED);
        entity.setOccurredAt(occurredAt);
        entity.setReconciled(true);

        when(jpa.findByIdAndCompanyId(51L, 7L)).thenReturn(Optional.of(entity));

        PhysicalEvent result = adapter.findByIdAndCompanyId(51L, 7L).orElseThrow();

        assertAll(
                () -> assertEquals(51L, result.getId()),
                () -> assertEquals(7L, result.getCompanyId()),
                () -> assertEquals(13L, result.getSensorNodeId()),
                () -> assertEquals(21L, result.getZoneId()),
                () -> assertEquals(PhysicalEventType.DOOR_OPENED, result.getEventType()),
                () -> assertEquals(occurredAt, result.getOccurredAt()),
                () -> assertTrue(result.isReconciled())
        );

        verify(jpa).findByIdAndCompanyId(51L, 7L);
        verifyNoMoreInteractions(jpa);
    }

    @Test
    void returnsEmptyWhenScopedLookupDoesNotFindEventForCompany() {
        when(jpa.findByIdAndCompanyId(51L, 8L)).thenReturn(Optional.empty());

        Optional<PhysicalEvent> result = adapter.findByIdAndCompanyId(51L, 8L);

        assertTrue(result.isEmpty());

        verify(jpa).findByIdAndCompanyId(51L, 8L);
        verifyNoMoreInteractions(jpa);
    }
}
