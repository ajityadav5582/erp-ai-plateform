package com.erp.business.inventory.batch;

import com.erp.business.inventory.batch.dto.BatchTraceResponse;
import com.erp.business.inventory.batch.dto.ExpiryReportResponse;
import com.erp.business.inventory.batch.dto.ItemBatchResponse;
import com.erp.business.inventory.batch.dto.ItemSerialResponse;
import com.erp.business.inventory.batch.exception.BatchSerialConflictException;
import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.ItemBatch;
import com.erp.business.inventory.domain.ItemSerialNumber;
import com.erp.business.inventory.domain.ItemSerialStatus;
import com.erp.business.inventory.domain.ItemType;
import com.erp.business.inventory.infrastructure.persistence.ItemBatchRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemSerialNumberRepository;
import com.erp.business.inventory.interfaces.batch.BatchSerialTrackingService;
import com.erp.business.inventory.interfaces.batch.InboundBatchSerialRequest;
import com.erp.business.inventory.interfaces.batch.OutboundLotAllocation;
import com.erp.business.inventory.interfaces.batch.OutboundLotRequest;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Opt-in FEFO batch/expiry and serial-number tracking implementation.
 * Untracked items and SERVICE/FINISHED_GOODS items bypass tracking cleanly.
 */
@Service
public class BatchSerialTrackingServiceImpl implements BatchSerialTrackingService {

    public static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");

    private final ItemRepository itemRepository;
    private final ItemBatchRepository batchRepository;
    private final ItemSerialNumberRepository serialRepository;

    @Autowired(required = false)
    private JdbcTemplate jdbcTemplate;

    private com.erp.business.inventory.infrastructure.persistence.WarehouseRepository warehouseRepository;
    private BusinessContextAccessor context;

    @Autowired(required = false)
    public void setWarehouseRepository(
            com.erp.business.inventory.infrastructure.persistence.WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    @Autowired(required = false)
    public void setContext(BusinessContextAccessor context) {
        this.context = context;
    }

    public BatchSerialTrackingServiceImpl(ItemRepository itemRepository,
                                          ItemBatchRepository batchRepository,
                                          ItemSerialNumberRepository serialRepository) {
        this.itemRepository = itemRepository;
        this.batchRepository = batchRepository;
        this.serialRepository = serialRepository;
    }

    @Override
    @Transactional
    public void recordInbound(InboundBatchSerialRequest request) {
        if (request == null || request.tenantId() == null || request.companyId() == null
                || request.itemId() == null || request.quantity() == null
                || request.quantity().signum() <= 0) {
            return;
        }
        Item item = itemRepository.findByTenantIdAndCompanyIdAndId(
                request.tenantId(), request.companyId(), request.itemId()).orElse(null);
        if (item == null || !isTrackingEligible(item)) {
            return;
        }

        long branchId = resolveBranchId(request.tenantId(), request.companyId(),
                request.branchId(), request.warehouseId());
        boolean batchTracked = Boolean.TRUE.equals(item.getIsBatchTracked()) || Boolean.TRUE.equals(item.getIsExpiryTracked());
        boolean expiryTracked = Boolean.TRUE.equals(item.getIsExpiryTracked());
        boolean serialTracked = Boolean.TRUE.equals(item.getIsSerialTracked());

        if (!batchTracked && !serialTracked) {
            return;
        }

        if (batchTracked) {
            String batchNo = request.batchNumber() != null ? request.batchNumber().trim() : "";
            if (batchNo.isEmpty()) {
                throw new IllegalArgumentException(
                        "Batch number is required when receiving batch-tracked item '" + item.getNameEn() + "'.");
            }
            if (expiryTracked && request.expiryDate() == null) {
                throw new IllegalArgumentException(
                        "Expiry date is required when receiving expiry-tracked item '" + item.getNameEn() + "'.");
            }
            ItemBatch batch = batchRepository.findForUpdate(
                    request.tenantId(), request.companyId(), branchId, item.getId(), batchNo).orElse(null);
            if (batch == null) {
                batch = ItemBatch.create(
                        request.tenantId(), request.companyId(), branchId, item.getId(),
                        batchNo, request.manufacturedDate(), request.expiryDate(),
                        request.quantity(), request.unitCost());
            } else {
                batch.addQuantity(request.quantity(), request.unitCost(),
                        request.manufacturedDate(), request.expiryDate());
            }
            batchRepository.save(batch);
        }

        if (serialTracked) {
            int expectedCount = toExactUnitCount(request.quantity(), item.getNameEn());
            List<String> normalizedSerials = normalizeSerials(request.serialNumbers());
            if (normalizedSerials.size() != expectedCount) {
                throw new IllegalArgumentException(
                        "Expected " + expectedCount + " serial number(s) for serialized item '"
                                + item.getNameEn() + "', got " + normalizedSerials.size() + ".");
            }
            for (String serial : normalizedSerials) {
                if (serialRepository.findBySerialForUpdate(
                        request.tenantId(), request.companyId(), item.getId(), serial).isPresent()) {
                    throw new BatchSerialConflictException(
                            "Duplicate serial number '" + serial + "' for item '" + item.getNameEn() + "'.");
                }
                ItemSerialNumber entity = ItemSerialNumber.receive(
                        request.tenantId(), request.companyId(), branchId, item.getId(),
                        serial, request.unitCost(), request.purchaseInvoiceId());
                try {
                    serialRepository.saveAndFlush(entity);
                } catch (DataIntegrityViolationException ex) {
                    throw new BatchSerialConflictException(
                            "Duplicate serial number '" + serial + "' for item '" + item.getNameEn() + "'.");
                }
            }
        }
    }

    @Override
    @Transactional
    public void reverseInbound(Long tenantId, Long companyId, Long branchId, Long itemId,
                               BigDecimal quantity, String batchNumber, List<String> serialNumbers) {
        if (tenantId == null || companyId == null || itemId == null) {
            return;
        }
        if (batchNumber != null && !batchNumber.isBlank() && quantity != null && quantity.signum() > 0) {
            long effectiveBranch = resolveBranchId(tenantId, companyId, branchId, null);
            batchRepository.findForUpdate(tenantId, companyId, effectiveBranch, itemId, batchNumber.trim())
                    .ifPresent(batch -> {
                        BigDecimal deduct = quantity.min(batch.getQuantityOnHand());
                        if (deduct.signum() > 0) {
                            batch.deductQuantity(deduct);
                            batchRepository.save(batch);
                        }
                    });
        }
        if (serialNumbers != null && !serialNumbers.isEmpty()) {
            for (String raw : serialNumbers) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                serialRepository.findBySerialForUpdate(tenantId, companyId, itemId, raw.trim())
                        .ifPresent(serial -> {
                            if (serial.getStatus() == ItemSerialStatus.IN_STOCK) {
                                serial.markWrittenOff();
                                serialRepository.save(serial);
                            }
                        });
            }
        }
    }

    @Override
    @Transactional
    public OutboundLotAllocation allocateOutbound(OutboundLotRequest request) {
        if (request == null || request.tenantId() == null || request.companyId() == null
                || request.itemId() == null || request.quantity() == null
                || request.quantity().signum() <= 0) {
            return OutboundLotAllocation.empty();
        }
        Item item = itemRepository.findByTenantIdAndCompanyIdAndId(
                request.tenantId(), request.companyId(), request.itemId()).orElse(null);
        if (item == null || !isTrackingEligible(item)) {
            return OutboundLotAllocation.empty();
        }

        boolean batchTracked = Boolean.TRUE.equals(item.getIsBatchTracked()) || Boolean.TRUE.equals(item.getIsExpiryTracked());
        boolean serialTracked = Boolean.TRUE.equals(item.getIsSerialTracked());
        if (!batchTracked && !serialTracked) {
            return OutboundLotAllocation.empty();
        }

        LocalDate today = LocalDate.now(NEPAL_ZONE);
        LocalDate soldAt = request.documentDate() != null ? request.documentDate() : today;
        long effectiveBranch = resolveBranchId(request.tenantId(), request.companyId(),
                request.branchId(), request.warehouseId());

        String allocatedBatch = null;
        LocalDate allocatedExpiry = null;
        String allocatedSerial = null;
        LocalDate warrantyUntil = null;

        if (batchTracked) {
            BatchPickResult batchPick = allocateFefoBatches(request, item, effectiveBranch, today);
            allocatedBatch = batchPick.batchNumber();
            allocatedExpiry = batchPick.expiryDate();
        }

        if (serialTracked) {
            SerialPickResult serialPick = allocateSerialNumbers(request, item, effectiveBranch, soldAt);
            allocatedSerial = serialPick.serialNumber();
            warrantyUntil = serialPick.warrantyUntil();
        }

        return new OutboundLotAllocation(allocatedBatch, allocatedExpiry, allocatedSerial, warrantyUntil);
    }

    @Override
    @Transactional
    public void releaseOutboundForInvoice(Long tenantId, Long companyId, Long salesInvoiceId) {
        if (tenantId == null || companyId == null || salesInvoiceId == null) {
            return;
        }
        List<ItemSerialNumber> soldSerials = serialRepository
                .findByTenantIdAndCompanyIdAndSalesInvoiceIdAndStatus(
                        tenantId, companyId, salesInvoiceId, ItemSerialStatus.SOLD);
        for (ItemSerialNumber serial : soldSerials) {
            serial.releaseToStock();
            serialRepository.save(serial);
        }
    }

    private BatchPickResult allocateFefoBatches(OutboundLotRequest request, Item item,
                                                long effectiveBranch, LocalDate today) {
        BigDecimal needed = request.quantity();
        if (request.requestedBatchNumber() != null && !request.requestedBatchNumber().isBlank()) {
            String requestedBatch = request.requestedBatchNumber().trim();
            ItemBatch batch = (effectiveBranch > 0
                    ? batchRepository.findForUpdate(request.tenantId(), request.companyId(), effectiveBranch, item.getId(), requestedBatch)
                    : batchRepository.findFefoForUpdateAnyBranch(request.tenantId(), request.companyId(), item.getId()).stream()
                            .filter(b -> requestedBatch.equals(b.getBatchNumber()))
                            .findFirst())
                    .orElseThrow(() -> new BatchSerialConflictException(
                            "Batch '" + requestedBatch + "' for item '" + item.getNameEn() + "' was not found in stock."));

            if (batch.isExpiredOn(today)) {
                throw new BatchSerialConflictException(
                        "Cannot sell expired batch '" + batch.getBatchNumber() + "' for item '"
                                + item.getNameEn() + "' (expired " + batch.getExpiryDate() + ").");
            }
            if (batch.getQuantityOnHand().compareTo(needed) < 0) {
                throw new BatchSerialConflictException(
                        "Batch '" + batch.getBatchNumber() + "' for item '" + item.getNameEn()
                                + "' has only " + batch.getQuantityOnHand().stripTrailingZeros().toPlainString()
                                + " available (requested " + needed.stripTrailingZeros().toPlainString() + ").");
            }
            batch.deductQuantity(needed);
            batchRepository.save(batch);
            return new BatchPickResult(batch.getBatchNumber(), batch.getExpiryDate());
        }

        List<ItemBatch> candidates;
        if (effectiveBranch > 0) {
            boolean isHo = isHeadOfficeBranch(request.tenantId(), request.companyId(), effectiveBranch);
            candidates = isHo
                    ? batchRepository.findFefoForUpdateByBranch(
                            request.tenantId(), request.companyId(), effectiveBranch, item.getId(), true)
                    : batchRepository.findFefoForUpdateByBranch(
                            request.tenantId(), request.companyId(), effectiveBranch, item.getId());
        } else {
            candidates = batchRepository.findFefoForUpdateAnyBranch(
                    request.tenantId(), request.companyId(), item.getId());
        }

        List<ItemBatch> sellable = new ArrayList<>();
        boolean hasExpiredStock = false;
        BigDecimal totalSellable = BigDecimal.ZERO;
        for (ItemBatch candidate : candidates) {
            if (candidate.isExpiredOn(today)) {
                if (candidate.getQuantityOnHand().signum() > 0) {
                    hasExpiredStock = true;
                }
                continue;
            }
            sellable.add(candidate);
            totalSellable = totalSellable.add(candidate.getQuantityOnHand());
        }

        // A branch-scoped lookup can come up short against the stock ledger when a batch row
        // was written under a different (or no) branch — e.g. a receipt whose document
        // carried no branch stored the batch under branch 0, while POS queries its own
        // branch. The ledger (per warehouse) is the source of truth for what is on hand, so
        // fall back to all branches for the same item before reporting the stock as missing.
        if (effectiveBranch > 0 && totalSellable.compareTo(needed) < 0) {
            List<ItemBatch> anyBranch = batchRepository.findFefoForUpdateAnyBranch(
                    request.tenantId(), request.companyId(), item.getId());
            for (ItemBatch candidate : anyBranch) {
                if (sellable.contains(candidate)) {
                    continue;
                }
                if (candidate.isExpiredOn(today)) {
                    if (candidate.getQuantityOnHand().signum() > 0) {
                        hasExpiredStock = true;
                    }
                    continue;
                }
                sellable.add(candidate);
                totalSellable = totalSellable.add(candidate.getQuantityOnHand());
            }
        }

        if (totalSellable.compareTo(needed) < 0) {
            if (hasExpiredStock) {
                throw new BatchSerialConflictException(
                        "Cannot sell item '" + item.getNameEn() + "': available batch stock is expired "
                                + "(FEFO blocks selling expired batches).");
            }
            throw new BatchSerialConflictException(
                    "Insufficient non-expired batch stock for item '" + item.getNameEn()
                            + "' (available " + totalSellable.stripTrailingZeros().toPlainString()
                            + ", requested " + needed.stripTrailingZeros().toPlainString() + ").");
        }

        BigDecimal remaining = needed;
        Set<String> consumedBatches = new LinkedHashSet<>();
        LocalDate earliestExpiry = null;

        for (ItemBatch batch : sellable) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal take = remaining.min(batch.getQuantityOnHand());
            if (take.signum() <= 0) {
                continue;
            }
            batch.deductQuantity(take);
            batchRepository.save(batch);
            consumedBatches.add(batch.getBatchNumber());
            if (batch.getExpiryDate() != null && (earliestExpiry == null || batch.getExpiryDate().isBefore(earliestExpiry))) {
                earliestExpiry = batch.getExpiryDate();
            }
            remaining = remaining.subtract(take);
        }

        String joinedBatches = String.join(", ", consumedBatches);
        if (joinedBatches.length() > 100) {
            joinedBatches = joinedBatches.substring(0, 97) + "...";
        }
        return new BatchPickResult(joinedBatches, earliestExpiry);
    }

    private SerialPickResult allocateSerialNumbers(OutboundLotRequest request, Item item,
                                                   long effectiveBranch, LocalDate soldAt) {
        int neededCount = toExactUnitCount(request.quantity(), item.getNameEn());
        List<ItemSerialNumber> chosen = new ArrayList<>();

        if (request.requestedSerialNumbers() != null && !request.requestedSerialNumbers().isEmpty()) {
            List<String> requested = normalizeSerials(request.requestedSerialNumbers());
            if (requested.size() != neededCount) {
                throw new IllegalArgumentException(
                        "Expected " + neededCount + " serial number(s) for item '"
                                + item.getNameEn() + "', got " + requested.size() + ".");
            }
            for (String sn : requested) {
                ItemSerialNumber entity = serialRepository
                        .findBySerialForUpdate(request.tenantId(), request.companyId(), item.getId(), sn)
                        .orElseThrow(() -> new BatchSerialConflictException(
                                "Serial number '" + sn + "' was not found for item '" + item.getNameEn() + "'."));
                if (entity.getStatus() != ItemSerialStatus.IN_STOCK) {
                    throw new BatchSerialConflictException(
                            "Serial number '" + sn + "' for item '" + item.getNameEn()
                                    + "' is not available (status=" + entity.getStatus() + ").");
                }
                chosen.add(entity);
            }
        } else {
            List<ItemSerialNumber> available = serialRepository.findAvailableForUpdate(
                    request.tenantId(), request.companyId(), effectiveBranch, item.getId());
            if (available.size() < neededCount) {
                throw new BatchSerialConflictException(
                        "Insufficient in-stock serial numbers for serialized item '" + item.getNameEn()
                                + "' (available " + available.size() + ", requested " + neededCount + ").");
            }
            chosen.addAll(available.subList(0, neededCount));
        }

        List<String> serialStrings = new ArrayList<>();
        LocalDate warrantyUntil = null;
        for (ItemSerialNumber serial : chosen) {
            LocalDate w = serial.markSold(request.salesInvoiceId(), soldAt, item.getWarrantyMonths());
            serialRepository.save(serial);
            serialStrings.add(serial.getSerialNumber());
            if (w != null && (warrantyUntil == null || w.isAfter(warrantyUntil))) {
                warrantyUntil = w;
            }
        }
        String joinedSerials = String.join(", ", serialStrings);
        if (joinedSerials.length() > 120) {
            joinedSerials = joinedSerials.substring(0, 117) + "...";
        }
        return new SerialPickResult(joinedSerials, warrantyUntil);
    }

    @Transactional(readOnly = true)
    public List<ItemBatchResponse> listBatches(Long tenantId, Long companyId, Long branchId,
                                               Long itemId, boolean includeZero) {
        LocalDate today = LocalDate.now(NEPAL_ZONE);
        List<ItemBatch> batches = batchRepository.findBatches(tenantId, companyId, branchId, itemId, includeZero);
        Map<Long, Item> itemMap = loadItemMap(tenantId, companyId);
        return batches.stream()
                .map(b -> toBatchResponse(b, itemMap.get(b.getItemId()), today))
                .toList();
    }

    @Transactional(readOnly = true)
    public ExpiryReportResponse getExpiryReport(Long tenantId, Long companyId, Long branchId, int daysHorizon) {
        int safeDays = Math.max(daysHorizon, 1);
        LocalDate today = LocalDate.now(NEPAL_ZONE);
        LocalDate cutoff = today.plusDays(safeDays);
        List<ItemBatch> activeBatches = batchRepository.findBatches(tenantId, companyId, branchId, null, false);
        Map<Long, Item> itemMap = loadItemMap(tenantId, companyId);

        List<ItemBatchResponse> flagged = new ArrayList<>();
        int expiredCount = 0;
        int expiringSoonCount = 0;
        BigDecimal totalValue = BigDecimal.ZERO;

        for (ItemBatch batch : activeBatches) {
            if (batch.getExpiryDate() == null || batch.getExpiryDate().isAfter(cutoff)) {
                continue;
            }
            ItemBatchResponse row = toBatchResponse(batch, itemMap.get(batch.getItemId()), today);
            flagged.add(row);
            totalValue = totalValue.add(row.costValue());
            if ("EXPIRED".equals(row.expiryStatus())) {
                expiredCount++;
            } else {
                expiringSoonCount++;
            }
        }
        return new ExpiryReportResponse(
                safeDays,
                today,
                expiredCount,
                expiringSoonCount,
                totalValue.setScale(2, RoundingMode.HALF_UP),
                flagged);
    }

    @Transactional(readOnly = true)
    public BatchTraceResponse getBatchTrace(Long tenantId, Long companyId, Long itemId, String batchNumber) {
        if (itemId == null || batchNumber == null || batchNumber.isBlank()) {
            throw new IllegalArgumentException("Both itemId and batchNumber are required for batch trace.");
        }
        String trimmedBatch = batchNumber.trim();
        Item item = itemRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, itemId).orElse(null);

        List<ItemBatch> batches = batchRepository.findBatches(tenantId, companyId, null, itemId, true).stream()
                .filter(b -> trimmedBatch.equalsIgnoreCase(b.getBatchNumber()))
                .toList();

        BigDecimal totalOnHand = batches.stream()
                .map(ItemBatch::getQuantityOnHand)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate manufacturedDate = batches.stream()
                .map(ItemBatch::getManufacturedDate)
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
        LocalDate expiryDate = batches.stream()
                .map(ItemBatch::getExpiryDate)
                .filter(Objects::nonNull)
                .findFirst().orElse(null);

        List<BatchTraceResponse.SourceReceipt> sources = new ArrayList<>();
        List<BatchTraceResponse.CustomerSale> sales = new ArrayList<>();

        if (jdbcTemplate != null) {
            sources = jdbcTemplate.query("""
                    SELECT gr.id AS grn_id,
                           gr.grn_number,
                           gr.receipt_date,
                           gr.po_number,
                           gr.supplier_name,
                           grl.received_quantity,
                           COALESCE(grl.effective_unit_cost, grl.unit_price, 0) AS unit_cost,
                           gr.warehouse_name
                    FROM public.goods_receipt_lines grl
                    JOIN public.goods_receipts gr ON gr.id = grl.goods_receipt_id
                    WHERE gr.tenant_id = ?
                      AND gr.company_id = ?
                      AND grl.item_id = ?
                      AND LOWER(COALESCE(grl.batch_number, '')) = LOWER(?)
                      AND gr.status <> 'CANCELLED'
                    ORDER BY gr.receipt_date DESC, gr.id DESC
                    """,
                    (rs, rowNum) -> new BatchTraceResponse.SourceReceipt(
                            rs.getLong("grn_id"),
                            rs.getString("grn_number"),
                            rs.getObject("receipt_date", LocalDate.class),
                            rs.getString("po_number"),
                            rs.getString("supplier_name"),
                            rs.getBigDecimal("received_quantity"),
                            rs.getBigDecimal("unit_cost"),
                            rs.getString("warehouse_name")),
                    tenantId, companyId, itemId, trimmedBatch);

            String likePattern = "%" + trimmedBatch.toLowerCase() + "%";
            sales = jdbcTemplate.query("""
                    SELECT si.id AS invoice_id,
                           si.invoice_number,
                           si.invoice_date,
                           si.customer_name,
                           si.customer_pan_number,
                           sil.quantity,
                           sil.line_amount,
                           si.status
                    FROM public.sales_invoice_lines sil
                    JOIN public.sales_invoices si ON si.id = sil.sales_invoice_id
                    WHERE si.tenant_id = ?
                      AND si.company_id = ?
                      AND sil.item_id = ?
                      AND LOWER(COALESCE(sil.batch_number, '')) LIKE ?
                      AND si.status <> 'CANCELLED'
                    ORDER BY si.invoice_date DESC, si.id DESC
                    """,
                    (rs, rowNum) -> new BatchTraceResponse.CustomerSale(
                            rs.getLong("invoice_id"),
                            rs.getString("invoice_number"),
                            rs.getObject("invoice_date", LocalDate.class),
                            rs.getString("customer_name"),
                            rs.getString("customer_pan_number"),
                            rs.getBigDecimal("quantity"),
                            rs.getBigDecimal("line_amount"),
                            rs.getString("status")),
                    tenantId, companyId, itemId, likePattern);
        }

        return new BatchTraceResponse(
                itemId,
                item != null ? item.getSku() : null,
                item != null ? item.getNameEn() : null,
                trimmedBatch,
                totalOnHand,
                manufacturedDate,
                expiryDate,
                sources,
                sales);
    }

    @Transactional(readOnly = true)
    public List<ItemSerialResponse> listSerials(Long tenantId, Long companyId, Long branchId,
                                                Long itemId, ItemSerialStatus status, String search) {
        String normalizedSearch = search != null && !search.isBlank() ? search.trim() : null;
        List<ItemSerialNumber> serials = serialRepository.searchSerials(
                tenantId, companyId, branchId, itemId, status, normalizedSearch);
        Map<Long, Item> itemMap = loadItemMap(tenantId, companyId);
        return serials.stream()
                .map(s -> {
                    Item item = itemMap.get(s.getItemId());
                    return new ItemSerialResponse(
                            s.getId(),
                            s.getItemId(),
                            item != null ? item.getSku() : null,
                            item != null ? item.getNameEn() : null,
                            s.getBranchId(),
                            s.getSerialNumber(),
                            s.getStatus(),
                            s.getUnitCost(),
                            s.getPurchaseInvoiceId(),
                            s.getSalesInvoiceId(),
                            s.getSoldAt(),
                            s.getWarrantyUntil());
                })
                .toList();
    }

    private ItemBatchResponse toBatchResponse(ItemBatch batch, Item item, LocalDate today) {
        BigDecimal qty = batch.getQuantityOnHand() != null ? batch.getQuantityOnHand() : BigDecimal.ZERO;
        BigDecimal cost = batch.getUnitCost() != null ? batch.getUnitCost() : BigDecimal.ZERO;
        BigDecimal costValue = qty.multiply(cost).setScale(2, RoundingMode.HALF_UP);
        Long daysRemaining = batch.getExpiryDate() != null
                ? ChronoUnit.DAYS.between(today, batch.getExpiryDate())
                : null;
        String status;
        if (batch.getExpiryDate() == null) {
            status = "NO_EXPIRY";
        } else if (batch.getExpiryDate().isBefore(today)) {
            status = "EXPIRED";
        } else if (!batch.getExpiryDate().isAfter(today.plusDays(90))) {
            status = "EXPIRING_SOON";
        } else {
            status = "OK";
        }
        return new ItemBatchResponse(
                batch.getId(),
                batch.getItemId(),
                item != null ? item.getSku() : null,
                item != null ? item.getNameEn() : null,
                batch.getBranchId(),
                batch.getBatchNumber(),
                batch.getManufacturedDate(),
                batch.getExpiryDate(),
                qty,
                cost,
                costValue,
                status,
                daysRemaining);
    }

    private Map<Long, Item> loadItemMap(Long tenantId, Long companyId) {
        Map<Long, Item> map = new HashMap<>();
        itemRepository.findByTenantIdAndCompanyIdOrderBySkuAsc(tenantId, companyId)
                .forEach(item -> map.put(item.getId(), item));
        return map;
    }

    /**
     * Resolves the branch that owns the batch row for this movement.
     *
     * <p>The explicit document branch wins when present. When it is absent, the branch is
     * resolved from the warehouse the stock physically sits in: {@code item_batches} rows are
     * per-branch while the stock ledger is per-warehouse, so the warehouse is the
     * authoritative location. Falls back to {@code 0} when neither is available.
     */
    private boolean isHeadOfficeBranch(Long tenantId, Long companyId, Long branchId) {
        if (branchId == null || branchId <= 0) {
            return false;
        }
        if (context != null) {
            return context.isHeadOfficeBranch(tenantId, companyId, branchId);
        }
        BranchContext.BranchSnapshot snapshot = BranchContext.getSnapshot();
        if (snapshot != null && snapshot.matchesScope(tenantId, companyId)) {
            if (snapshot.headOfficeBranchId() != null) {
                return branchId.equals(snapshot.headOfficeBranchId());
            }
            return branchId.equals(snapshot.selectedBranchId()) && snapshot.selectedHeadOffice();
        }
        return false;
    }

    private long resolveBranchId(Long tenantId, Long companyId, Long branchId, Long warehouseId) {
        if (branchId != null && branchId > 0) {
            return branchId;
        }
        Long warehouseBranch = null;
        if (warehouseId != null && warehouseRepository != null) {
            warehouseBranch = warehouseRepository
                    .findByTenantIdAndCompanyIdAndId(tenantId, companyId, warehouseId)
                    .map(com.erp.business.inventory.domain.Warehouse::getBranchId)
                    .filter(id -> id != null && id > 0)
                    .orElse(null);
        }
        if (context != null) {
            Long resolved = context.resolveWritableBranchId(companyId, warehouseBranch);
            if (resolved != null && resolved > 0) {
                return resolved;
            }
        }
        if (warehouseBranch != null) {
            return warehouseBranch;
        }
        Long active = BranchContext.getBranchId();
        if (active != null && active > 0) {
            return active;
        }
        throw new IllegalStateException(
                "Branch context is missing; cannot resolve batch/serial tracking without a valid branch");
    }

    private static boolean isTrackingEligible(Item item) {
        if (item.getItemType() == ItemType.SERVICE || item.getItemType() == ItemType.FINISHED_GOODS) {
            return false;
        }
        return Boolean.TRUE.equals(item.getIsBatchTracked())
                || Boolean.TRUE.equals(item.getIsExpiryTracked())
                || Boolean.TRUE.equals(item.getIsSerialTracked());
    }

    private static int toExactUnitCount(BigDecimal quantity, String itemName) {
        try {
            BigDecimal normalized = quantity.stripTrailingZeros();
            int count = normalized.intValueExact();
            if (count <= 0) {
                throw new IllegalArgumentException("Quantity must be at least 1 for serialized item '" + itemName + "'.");
            }
            return count;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                    "Serialized item '" + itemName + "' requires a whole-unit integer quantity.");
        }
    }

    private static List<String> normalizeSerials(List<String> serials) {
        if (serials == null || serials.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : serials) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String trimmed = raw.trim();
            if (!unique.add(trimmed)) {
                throw new BatchSerialConflictException("Duplicate serial number '" + trimmed + "' in request.");
            }
        }
        return List.copyOf(unique);
    }

    private record BatchPickResult(String batchNumber, LocalDate expiryDate) {
    }

    private record SerialPickResult(String serialNumber, LocalDate warrantyUntil) {
    }
}
