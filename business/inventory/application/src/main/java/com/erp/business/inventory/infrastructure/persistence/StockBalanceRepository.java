package com.erp.business.inventory.infrastructure.persistence;

import com.erp.business.inventory.domain.StockBalance;
import com.erp.business.inventory.report.dto.StockAlertDto;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@link StockBalance} aggregate.
 *
 * <p>Every finder is tenant- and company-scoped: the two ids are always the
 * leading parameters, so a query can never leak a row across a company boundary
 * even if a caller passes the wrong combination.
 */
public interface StockBalanceRepository extends JpaRepository<StockBalance, Long> {

    Optional<StockBalance> findByTenantIdAndCompanyIdAndWarehouseIdAndItemIdAndUnitId(
            Long tenantId, Long companyId, Long warehouseId, Long itemId, Long unitId);

    List<StockBalance> findByTenantIdAndCompanyIdAndItemIdAndUnitId(
            Long tenantId, Long companyId, Long itemId, Long unitId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sb FROM StockBalance sb WHERE sb.tenantId = :tenantId AND sb.companyId = :companyId " +
            "AND sb.warehouseId = :warehouseId AND sb.itemId = :itemId AND sb.unitId = :unitId")
    Optional<StockBalance> findForUpdate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("warehouseId") Long warehouseId,
            @Param("itemId") Long itemId,
            @Param("unitId") Long unitId);

    /**
     * Checks if an item has any non-zero stock on hand across all warehouses and units.
     * Returns true if the item has on_hand_qty > 0 or reserved_qty > 0 in any stock balance.
     */
    @Query("SELECT CASE WHEN COUNT(sb) > 0 THEN true ELSE false END " +
            "FROM StockBalance sb " +
            "WHERE sb.tenantId = :tenantId " +
            "  AND sb.companyId = :companyId " +
            "  AND sb.itemId = :itemId " +
            "  AND (sb.onHandQty > 0 OR sb.reservedQty > 0)")
    boolean hasNonZeroStock(@Param("tenantId") Long tenantId,
                            @Param("companyId") Long companyId,
                            @Param("itemId") Long itemId);

    @Query(nativeQuery = true,
            value = "SELECT sb.item_id AS itemId, " +
                    "i.sku AS sku, " +
                    "i.name_en AS itemName, " +
                    "sb.unit_id AS unitId, " +
                    "u.code AS unitCode, " +
                    "sb.warehouse_id AS warehouseId, " +
                    "w.code AS warehouseCode, " +
                    "w.name AS warehouseName, " +
                    "sb.on_hand_qty AS onHand, " +
                    "sb.reserved_qty AS reserved, " +
                    "(sb.on_hand_qty - sb.reserved_qty) AS available, " +
                    "sb.last_movement_at AS lastMovementAt " +
                  "FROM stock_balances sb " +
                  "JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id " +
                  "JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id " +
                  "JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id " +
                  "WHERE sb.tenant_id = :tenantId " +
                    "AND sb.company_id = :companyId " +
                    "AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId) " +
                    "AND (:itemId IS NULL OR sb.item_id = :itemId) " +
                    "AND (:inStockOnly = FALSE OR sb.on_hand_qty > 0) " +
                    "AND (:branchId IS NULL OR w.branch_id = :branchId) ",
            countQuery = "SELECT COUNT(*) " +
                  "FROM stock_balances sb " +
                  "JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id " +
                  "JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id " +
                  "JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id " +
                  "WHERE sb.tenant_id = :tenantId " +
                    "AND sb.company_id = :companyId " +
                    "AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId) " +
                    "AND (:itemId IS NULL OR sb.item_id = :itemId) " +
                    "AND (:inStockOnly = FALSE OR sb.on_hand_qty > 0) " +
                    "AND (:branchId IS NULL OR w.branch_id = :branchId) ")
    Page<StockOnHandProjection> findOnHand(
            Long tenantId, Long companyId, Long warehouseId, Long itemId, boolean inStockOnly, Long branchId, Pageable pageable);

    @Query(nativeQuery = true,
            value = """
                SELECT sb.item_id AS itemId,
                       i.sku AS sku,
                       i.name_en AS itemName,
                       sb.unit_id AS unitId,
                       u.code AS unitCode,
                       sb.warehouse_id AS warehouseId,
                       w.code AS warehouseCode,
                       w.name AS warehouseName,
                       sb.on_hand_qty AS onHand,
                       sb.reserved_qty AS reserved,
                       (sb.on_hand_qty - sb.reserved_qty) AS available,
                       i.min_stock_level AS minStockLevel,
                       i.reorder_level AS reorderLevel,
                       i.reorder_quantity AS reorderQuantity,
                       sb.last_movement_at AS lastMovementAt
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND (sb.on_hand_qty - sb.reserved_qty) <= COALESCE(i.reorder_level, 0)
                ORDER BY (sb.on_hand_qty - sb.reserved_qty) ASC NULLS FIRST
                """,
            countQuery = """
                SELECT COUNT(*)
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND (sb.on_hand_qty - sb.reserved_qty) <= COALESCE(i.reorder_level, 0)
                """)
    Page<LowStockProjection> findLowStock(Long tenantId, Long companyId, Long warehouseId, Long branchId, Pageable pageable);

    @Query(nativeQuery = true,
            value = """
                SELECT sb.item_id AS itemId,
                       i.sku AS sku,
                       i.name_en AS itemName,
                       sb.unit_id AS unitId,
                       u.code AS unitCode,
                       sb.warehouse_id AS warehouseId,
                       w.code AS warehouseCode,
                       w.name AS warehouseName,
                       sb.on_hand_qty AS onHand,
                       sb.reserved_qty AS reserved,
                       (sb.on_hand_qty - sb.reserved_qty) AS available,
                       COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price) AS unitCost,
                       (sb.on_hand_qty * COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price)) AS onHandValue,
                       (sb.reserved_qty * COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price)) AS reservedValue,
                       ((sb.on_hand_qty - sb.reserved_qty) * COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price)) AS availableValue,
                       (COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price) IS NULL) AS costBasisMissing,
                       sb.last_movement_at AS lastMovementAt
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND sb.on_hand_qty > 0
                ORDER BY (sb.on_hand_qty * COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price)) DESC NULLS LAST
                """,
            countQuery = """
                SELECT COUNT(*)
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND sb.on_hand_qty > 0
                """)
    Page<StockValuationProjection> findValuation(Long tenantId, Long companyId, Long warehouseId, Long branchId, Pageable pageable);

    @Query(nativeQuery = true,
            value = """
                SELECT SUM(sb.on_hand_qty * COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price)) AS totalOnHandValue,
                       SUM(sb.reserved_qty * COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price)) AS totalReservedValue,
                       SUM((sb.on_hand_qty - sb.reserved_qty) * COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price)) AS totalAvailableValue,
                       COUNT(sb.item_id) AS itemsValued,
                       COUNT(*) FILTER (WHERE COALESCE(NULLIF(sb.unit_cost, 0), i.purchase_price) IS NULL) AS itemsMissingCost
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND sb.on_hand_qty > 0
                """)
    StockValuationTotalsProjection sumValuation(Long tenantId, Long companyId, Long warehouseId, Long branchId);

    @Query(nativeQuery = true,
            value = """
                SELECT sb.item_id AS itemId,
                       i.sku AS sku,
                       i.name_en AS itemName,
                       sb.unit_id AS unitId,
                       u.code AS unitCode,
                       sb.warehouse_id AS warehouseId,
                       w.code AS warehouseCode,
                       w.name AS warehouseName,
                       sb.on_hand_qty AS onHand,
                       sb.reserved_qty AS reserved,
                       (sb.on_hand_qty - sb.reserved_qty) AS available,
                       w.allow_negative_stock AS negativeStockAllowed,
                       sb.last_movement_at AS lastMovementAt
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND sb.on_hand_qty < 0
                ORDER BY sb.on_hand_qty ASC NULLS LAST
                """,
            countQuery = """
                SELECT COUNT(*)
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND sb.on_hand_qty < 0
                """)
    Page<NegativeStockProjection> findNegativeStock(Long tenantId, Long companyId, Long warehouseId, Long branchId, Pageable pageable);

    @Query(nativeQuery = true,
            value = """
                SELECT sb.item_id AS itemId,
                       i.sku AS sku,
                       i.name_en AS itemName,
                       sb.unit_id AS unitId,
                       u.code AS unitCode,
                       sb.warehouse_id AS warehouseId,
                       w.code AS warehouseCode,
                       w.name AS warehouseName,
                       sb.on_hand_qty AS onHand,
                       sb.reserved_qty AS reserved,
                       (sb.on_hand_qty - sb.reserved_qty) AS available,
                       i.purchase_price AS unitCost,
                       (sb.on_hand_qty * i.purchase_price) AS onHandValue,
                       sb.last_movement_at AS lastMovementAt,
                       EXTRACT(EPOCH FROM (now() - sb.last_movement_at)) / 86400 AS daysSinceMovement
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND sb.on_hand_qty > 0
                  AND sb.last_movement_at IS NOT NULL
                  AND EXTRACT(EPOCH FROM (now() - sb.last_movement_at)) / 86400 >= :minDays
                ORDER BY daysSinceMovement DESC NULLS LAST
                """,
            countQuery = """
                SELECT COUNT(*)
                FROM stock_balances sb
                JOIN items i ON i.id = sb.item_id AND i.tenant_id = sb.tenant_id AND i.company_id = sb.company_id
                JOIN inventory_units u ON u.id = sb.unit_id AND u.tenant_id = sb.tenant_id AND u.company_id = sb.company_id
                JOIN warehouses w ON w.id = sb.warehouse_id AND w.tenant_id = sb.tenant_id AND w.company_id = sb.company_id
                WHERE sb.tenant_id = :tenantId
                  AND sb.company_id = :companyId
                  AND (:warehouseId IS NULL OR sb.warehouse_id = :warehouseId)
                  AND (:branchId IS NULL OR w.branch_id = :branchId)
                  AND sb.on_hand_qty > 0
                  AND sb.last_movement_at IS NOT NULL
                  AND EXTRACT(EPOCH FROM (now() - sb.last_movement_at)) / 86400 >= :minDays
                """)
    Page<StockAgingProjection> findAging(Long tenantId, Long companyId, Long warehouseId, long minDays, Long branchId, Pageable pageable);

    @Query("""
            SELECT new com.erp.business.inventory.report.dto.StockAlertDto(
                sb.itemId,
                i.sku,
                i.nameEn,
                sb.warehouseId,
                w.code,
                w.name,
                w.branchId,
                sb.unitId,
                u.code,
                sb.onHandQty,
                sb.reservedQty,
                i.minStockLevel,
                i.reorderLevel,
                i.reorderQuantity,
                w.allowNegativeStock,
                sb.lastMovementAt
            )
            FROM StockBalance sb
            JOIN Item i ON i.id = sb.itemId AND i.tenantId = sb.tenantId AND i.companyId = sb.companyId
            JOIN InventoryUnit u ON u.id = sb.unitId AND u.tenantId = sb.tenantId AND u.companyId = sb.companyId
            JOIN Warehouse w ON w.id = sb.warehouseId AND w.tenantId = sb.tenantId AND w.companyId = sb.companyId
            WHERE sb.tenantId = :tenantId
              AND sb.companyId = :companyId
              AND (:branchId IS NULL OR w.branchId = :branchId)
              AND (sb.onHandQty < 0 OR sb.onHandQty <= COALESCE(i.reorderLevel, 0))
            ORDER BY sb.onHandQty ASC
            """)
    List<StockAlertDto> findStockAlerts(@Param("tenantId") Long tenantId,
                                        @Param("companyId") Long companyId,
                                        @Param("branchId") Long branchId);
}
