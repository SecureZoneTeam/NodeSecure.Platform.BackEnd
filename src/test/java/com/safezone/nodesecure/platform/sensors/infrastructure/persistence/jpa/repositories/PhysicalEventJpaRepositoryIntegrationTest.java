package com.safezone.nodesecure.platform.sensors.infrastructure.persistence.jpa.repositories;

import com.safezone.nodesecure.platform.sensors.domain.model.valueobjects.PhysicalEventType;
import com.safezone.nodesecure.platform.sensors.infrastructure.persistence.jpa.entities.PhysicalEventJpaEntity;
import com.safezone.nodesecure.platform.support.MySqlTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PhysicalEventJpaRepositoryIntegrationTest {

    /** Dedicated schema inside the shared isolated MySQL test container (never FreeDB). */
    private static final String SCHEMA = "nodesecure_physical_events_it";

    @Autowired
    private PhysicalEventJpaRepository repository;

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        var mysql = MySqlTestContainer.get();
        String url = MySqlTestContainer.jdbcUrlFor(SCHEMA) + "&createDatabaseIfNotExist=true";
        MySqlTestContainer.assertIsolated(url);

        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Test
    void findsEventWhenIdAndCompanyMatch() {
        PhysicalEventJpaEntity saved = repository.saveAndFlush(createEvent(7L));

        var result = repository.findByIdAndCompanyId(saved.getId(), 7L);

        assertTrue(result.isPresent());
        assertEquals(saved.getId(), result.orElseThrow().getId());
        assertEquals(7L, result.orElseThrow().getCompanyId());
        assertEquals(13L, result.orElseThrow().getSensorNodeId());
    }

    @Test
    void doesNotFindEventWhenCompanyDoesNotMatch() {
        PhysicalEventJpaEntity saved = repository.saveAndFlush(createEvent(7L));

        var result = repository.findByIdAndCompanyId(saved.getId(), 8L);

        assertTrue(result.isEmpty());
    }

    @Test
    void doesNotFindEventWhenIdDoesNotExist() {
        var result = repository.findByIdAndCompanyId(Long.MAX_VALUE, 7L);

        assertTrue(result.isEmpty());
    }

    private PhysicalEventJpaEntity createEvent(Long companyId) {
        PhysicalEventJpaEntity entity = new PhysicalEventJpaEntity();
        entity.setCompanyId(companyId);
        entity.setSensorNodeId(13L);
        entity.setZoneId(21L);
        entity.setEventType(PhysicalEventType.DOOR_OPENED);
        entity.setOccurredAt(Instant.parse("2026-11-30T10:00:00Z"));
        entity.setReconciled(false);
        return entity;
    }
}
