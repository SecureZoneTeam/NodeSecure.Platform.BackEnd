package com.safezone.nodesecure.platform.inventory.domain.repositories;

import com.safezone.nodesecure.platform.inventory.domain.model.aggregates.StockMovement;
import com.safezone.nodesecure.platform.inventory.domain.model.valueobjects.StockMovementType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface StockMovementRepository {
    StockMovement save(StockMovement movement);

    Optional<StockMovement> findById(Long id);

    /** Movements of one organization; {@code warehouseScope} null = every warehouse, empty = none. */
    List<StockMovement> findAll(Long companyId, Long productId, Long warehouseId, StockMovementType type,
                                java.util.Collection<Long> warehouseScope);

    /** True when the warehouse registered at least one movement between {@code start} and {@code end} (inclusive). */
    default boolean existsByCompanyIdAndWarehouseIdAndOccurredAtBetween(
            Long companyId, Long warehouseId, Instant start, Instant end) {
        if (companyId == null || warehouseId == null || start == null || end == null || start.isAfter(end)) {
            return false;
        }
        return findAll(companyId, null, warehouseId, null, null).stream()
                .anyMatch(movement -> !movement.getOccurredAt().isBefore(start)
                        && !movement.getOccurredAt().isAfter(end));
    }
}
