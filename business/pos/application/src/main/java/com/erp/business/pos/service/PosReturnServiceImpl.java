package com.erp.business.pos.service;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.inventory.interfaces.stock.StockMovementLineRequest;
import com.erp.business.inventory.interfaces.stock.StockMovementService;
import com.erp.business.inventory.interfaces.stock.StockReceiptRequest;
import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.domain.PosTransactionLine;
import com.erp.business.pos.domain.PosTransactionStatus;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erpai.integration.ird.outbox.service.IrdOutboxService;
import com.erpai.integration.ird.port.FiscalCreditNoteCommand;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional
public class PosReturnServiceImpl implements PosReturnService {

    private final PosTransactionRepository transactionRepository;
    private final IrdOutboxService irdOutboxService;
    private final ApplicationEventPublisher eventPublisher;
    private final com.erp.business.pos.service.sequence.FiscalSequenceService fiscalSequenceService;
    private final StockMovementService stockMovementService;
    private final ItemService itemService;

    public PosReturnServiceImpl(PosTransactionRepository transactionRepository,
                               IrdOutboxService irdOutboxService,
                               ApplicationEventPublisher eventPublisher,
                               com.erp.business.pos.service.sequence.FiscalSequenceService fiscalSequenceService) {
        this(transactionRepository, irdOutboxService, eventPublisher, fiscalSequenceService, null, null);
    }

    @Autowired
    public PosReturnServiceImpl(PosTransactionRepository transactionRepository,
                               IrdOutboxService irdOutboxService,
                               ApplicationEventPublisher eventPublisher,
                               com.erp.business.pos.service.sequence.FiscalSequenceService fiscalSequenceService,
                               @Autowired(required = false) StockMovementService stockMovementService,
                               @Autowired(required = false) ItemService itemService) {
        this.transactionRepository = transactionRepository;
        this.irdOutboxService = irdOutboxService;
        this.eventPublisher = eventPublisher;
        this.fiscalSequenceService = fiscalSequenceService;
        this.stockMovementService = stockMovementService;
        this.itemService = itemService;
    }

    @Override
    public PosReturnResponse processSalesReturn(Long originalTransactionId, ReturnRequestDto dto) {
        PosTransaction original = transactionRepository.findById(originalTransactionId)
                .orElseThrow(() -> new IllegalArgumentException("Original transaction not found: " + originalTransactionId));

        if (original.getStatus() == PosTransactionStatus.VOIDED || original.getStatus() == PosTransactionStatus.CREDIT_NOTE) {
            throw new IllegalStateException("Transaction " + original.getTransactionNumber()
                    + " cannot be returned because it is in status: " + original.getStatus());
        }

        List<PosTransactionLine> creditLines = new ArrayList<>();
        int lineNo = 1;
        for (PosTransactionLine originalLine : original.getLines()) {
            PosTransactionLine creditLine = PosTransactionLine.builder()
                    .lineNumber(lineNo++)
                    .itemId(originalLine.getItemId())
                    .itemCode(originalLine.getItemCode())
                    .itemName(originalLine.getItemName())
                    .barcode(originalLine.getBarcode())
                    .uomCode(originalLine.getUomCode())
                    .quantity(originalLine.getQuantity().negate())
                    .unitPrice(originalLine.getUnitPrice())
                    .build();
            creditLines.add(creditLine);
        }

        String creditNoteNumber = fiscalSequenceService.nextNumber(
                original.getTenantId(), original.getCompanyId(), null, "CREDIT_NOTE", "CN-83/84-");

        PosTransaction creditNote = PosTransaction.builder()
                .transactionNumber(creditNoteNumber)
                .customerName(original.getCustomerName())
                .customerPanNumber(original.getCustomerPanNumber())
                .currency(original.getCurrency())
                .status(PosTransactionStatus.CREDIT_NOTE)
                .totalAmount(original.getTotalAmount().abs())
                .taxableAmount(original.getTaxableAmount().abs())
                .vatAmount(original.getVatAmount().abs())
                .lines(creditLines)
                .build();

        creditNote.assignScope(original.getTenantId(), original.getCompanyId());
        creditNote = transactionRepository.save(creditNote);

        // Restock returned items to warehouse inventory (only inventory-tracked, purchasable goods)
        if (stockMovementService != null && original.getWarehouseId() != null) {
            List<StockMovementLineRequest> stockLines = new ArrayList<>();
            for (PosTransactionLine originalLine : original.getLines()) {
                if (originalLine.getItemId() != null && originalLine.getQuantity() != null
                        && originalLine.getQuantity().signum() > 0) {
                    if (itemService != null) {
                        ItemService.ItemResponse item = itemService.findById(originalLine.getItemId()).orElse(null);
                        if (item != null && (!Boolean.TRUE.equals(item.getIsStockable())
                                || "SERVICE".equalsIgnoreCase(item.getItemType())
                                || Boolean.FALSE.equals(item.getIsPurchasable())
                                || "FINISHED_GOODS".equalsIgnoreCase(item.getItemType()))) {
                            continue; // Skip restocking for non-stock items / dishes / services
                        }
                    }
                    stockLines.add(new StockMovementLineRequest(
                            original.getWarehouseId(),
                            originalLine.getItemId(),
                            originalLine.getUomCode(),
                            originalLine.getQuantity()
                    ));
                }
            }
            if (!stockLines.isEmpty()) {
                StockReceiptRequest stockReq = new StockReceiptRequest(
                        "POS_RETURN",
                        creditNote.getId(),
                        creditNote.getTransactionNumber(),
                        Instant.now(),
                        original.getCashierId() != null ? original.getCashierId() : "system",
                        "POS Bill Return restock: " + (dto.reason() != null ? dto.reason() : "Customer Return"),
                        stockLines
                );
                stockMovementService.postReceipt(stockReq);
            }
        }

        original.voidTransaction(null, dto.reason() != null ? dto.reason() : "Customer Counter Return");
        transactionRepository.save(original);

        FiscalCreditNoteCommand command = new FiscalCreditNoteCommand(
                original.getTenantId(),
                original.getCompanyId(),
                creditNote.getTransactionNumber(),
                null,
                original.getTransactionNumber(),
                null,
                original.getCustomerPanNumber(),
                original.getCustomerName(),
                creditNote.getTotalAmount(),
                creditNote.getTaxableAmount(),
                creditNote.getVatAmount(),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                dto.reason(),
                true
        );

        irdOutboxService.enqueueCreditNote(
                original.getTenantId(),
                original.getCompanyId(),
                creditNote.getId(),
                command
        );

        return new PosReturnResponse(
                creditNote.getId(),
                creditNote.getTransactionNumber(),
                original.getId(),
                original.getTransactionNumber(),
                original.getCustomerName(),
                creditNote.getTotalAmount(),
                creditNote.getTaxableAmount(),
                creditNote.getVatAmount(),
                dto.reason()
        );
    }
}
