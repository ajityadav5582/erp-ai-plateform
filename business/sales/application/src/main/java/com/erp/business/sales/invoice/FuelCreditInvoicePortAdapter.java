package com.erp.business.sales.invoice;

import com.erp.business.inventory.interfaces.item.ItemService;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.domain.VatType;
import com.erp.business.sales.invoice.dto.CreateDirectSalesInvoiceRequest;
import com.erp.business.sales.invoice.dto.InvoiceLineRequest;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.interfaces.invoice.FuelCreditInvoicePort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Generates AR SalesInvoices from Petrol Pump vehicle credit slips without
 * double-deducting inventory (handled at shift closing by FuelMeterShiftService).
 */
@Service
@RequiredArgsConstructor
public class FuelCreditInvoicePortAdapter implements FuelCreditInvoicePort {

    private final SalesInvoiceService salesInvoiceService;
    private final SalesInvoiceRepository salesInvoiceRepository;
    private final ItemService itemService;

    @Override
    public Long createCreditSlipInvoice(Long tenantId, Long companyId, CreditSlipInvoiceCommand command) {
        var item = itemService.findById(command.fuelItemId())
                .orElseThrow(() -> new IllegalArgumentException("Fuel item not found: " + command.fuelItemId()));

        String unitCode = item.getUnitCode() != null && !item.getUnitCode().isBlank()
                ? item.getUnitCode() : "LTR";

        VatType vatType = VatType.TAXABLE;
        String taxability = item.getTaxabilityType();
        if (taxability != null) {
            try {
                vatType = VatType.valueOf(taxability.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                vatType = VatType.TAXABLE;
            }
        }

        BigDecimal vatRate = vatType == VatType.TAXABLE
                ? (item.getVatRate() != null ? item.getVatRate() : new BigDecimal("13"))
                : BigDecimal.ZERO;

        String driverName = command.driverName();
        String narration = String.format(
                "Fuel Credit Slip %s · Vehicle: %s%s",
                command.slipNo(),
                command.vehicleNo(),
                driverName != null && !driverName.isBlank()
                        ? " (" + driverName.trim() + ")"
                        : ""
        );
        String notes = command.notes() != null && !command.notes().isBlank()
                ? command.notes()
                : narration;

        var request = new CreateDirectSalesInvoiceRequest(
                command.customerId(),
                null,
                null,
                command.branchId(),
                null,
                command.invoiceDate(),
                command.invoiceDate().plusDays(15),
                Boolean.FALSE,
                "CREDIT",
                command.slipNo(),
                notes,
                List.of(new InvoiceLineRequest(
                        command.fuelItemId(),
                        unitCode,
                        command.liters(),
                        command.unitPrice(),
                        BigDecimal.ZERO,
                        vatType,
                        vatRate,
                        narration,
                        Boolean.TRUE
                )),
                command.fiscalYearId(),
                Boolean.FALSE
        );

        return salesInvoiceService.createDirectInvoice(tenantId, companyId, request).id();
    }

    @Override
    public Long createWalkInFuelSalesInvoice(Long tenantId, Long companyId, WalkInFuelSalesCommand command) {
        return createWalkInFuelSalesInvoiceSummary(tenantId, companyId, command).invoiceId();
    }

    @Override
    public WalkInFuelInvoiceSummary createWalkInFuelSalesInvoiceSummary(Long tenantId, Long companyId, WalkInFuelSalesCommand command) {
        if (command.lines() == null || command.lines().isEmpty()) {
            return new WalkInFuelInvoiceSummary(null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        String shiftNumber = command.shiftNumber();
        String reference = shiftNumber != null && !shiftNumber.isBlank()
                ? shiftNumber.trim() : null;

        if (reference != null && command.branchId() != null) {
            var existing = salesInvoiceRepository.findFirstByTenantIdAndCompanyIdAndBranchIdAndNotesContainingAndStatusNot(
                    tenantId, companyId, command.branchId(),
                    "Fuel Walk-in Sales · " + reference,
                    SalesInvoiceStatus.CANCELLED
            );
            if (existing.isPresent()) {
                var invoice = existing.get();
                return new WalkInFuelInvoiceSummary(
                        invoice.getId(),
                        safe(invoice.getTaxableAmount()),
                        safe(invoice.getExemptAmount()).add(safe(invoice.getZeroRatedAmount())),
                        safe(invoice.getExemptAmount()).add(safe(invoice.getZeroRatedAmount())),
                        safe(invoice.getVatAmount()),
                        safe(invoice.getTotalAmount())
                );
            }
        }

        List<InvoiceLineRequest> lines = new java.util.ArrayList<>();
        for (WalkInFuelLine line : command.lines()) {
            if (line.liters() == null || line.liters().signum() <= 0) {
                continue;
            }
            var item = itemService.findById(line.fuelItemId())
                    .orElseThrow(() -> new IllegalArgumentException("Fuel item not found: " + line.fuelItemId()));

            String unitCode = item.getUnitCode() != null && !item.getUnitCode().isBlank()
                    ? item.getUnitCode() : "LTR";

            VatType vatType = VatType.TAXABLE;
            String taxability = item.getTaxabilityType();
            if (taxability != null) {
                try {
                    vatType = VatType.valueOf(taxability.trim().toUpperCase());
                } catch (IllegalArgumentException ignored) {
                    vatType = VatType.TAXABLE;
                }
            }
            BigDecimal vatRate = vatType == VatType.TAXABLE
                    ? (item.getVatRate() != null ? item.getVatRate() : new BigDecimal("13"))
                    : BigDecimal.ZERO;

            BigDecimal unitPrice = line.unitPrice();
            if (unitPrice == null || unitPrice.signum() <= 0) {
                if (line.amount() != null && line.amount().signum() > 0) {
                    unitPrice = line.amount().divide(line.liters(), 4, java.math.RoundingMode.HALF_UP);
                }
            }
            if (line.amount() != null && line.amount().signum() > 0 && unitPrice != null) {
                BigDecimal computed = unitPrice.setScale(2, java.math.RoundingMode.HALF_UP);
                BigDecimal amount = line.amount().setScale(2, java.math.RoundingMode.HALF_UP);
                if (computed.subtract(amount).abs().compareTo(new BigDecimal("0.05")) > 0) {
                    unitPrice = line.amount().divide(line.liters(), 4, java.math.RoundingMode.HALF_UP);
                }
            }

            String narration = String.format(
                    "Fuel Walk-in Sales · %s (%s)",
                    item.getName(),
                    shiftNumber
            );
            lines.add(new InvoiceLineRequest(
                    line.fuelItemId(),
                    unitCode,
                    line.liters(),
                    unitPrice,
                    BigDecimal.ZERO,
                    vatType,
                    vatRate,
                    narration,
                    Boolean.TRUE
            ));
        }

        String paymentMethod;
        if (command.digitalCollected() != null && command.digitalCollected().signum() > 0
                && command.cashCollected() != null && command.cashCollected().signum() > 0) {
            paymentMethod = "SPLIT";
        } else if (command.digitalCollected() != null && command.digitalCollected().signum() > 0) {
            paymentMethod = "QR";
        } else {
            paymentMethod = "CASH";
        }

        StringBuilder notesBuilder = new StringBuilder();
        if (command.notes() != null && !command.notes().isBlank()) {
            if (!notesBuilder.isEmpty()) {
                notesBuilder.append(" · ");
            }
            notesBuilder.append(command.notes().trim());
        }
        String notes = notesBuilder.toString();

        String customerName;
        if (shiftNumber != null && !shiftNumber.isBlank()) {
            customerName = "Fuel Walk-in Sales · " + shiftNumber.trim();
        } else {
            customerName = "Cash Customer";
        }

        var request = new CreateDirectSalesInvoiceRequest(
                null,
                customerName,
                null,
                command.branchId(),
                null,
                command.invoiceDate(),
                command.invoiceDate(),
                Boolean.TRUE,
                paymentMethod,
                reference,
                notes,
                lines,
                command.fiscalYearId(),
                Boolean.TRUE
        );

        var response = salesInvoiceService.createDirectInvoice(tenantId, companyId, request);
        return new WalkInFuelInvoiceSummary(
                response.id(),
                safe(response.taxableAmount()),
                safe(response.exemptAmount()).add(safe(response.zeroRatedAmount())),
                safe(response.exemptAmount()).add(safe(response.zeroRatedAmount())),
                safe(response.vatAmount()),
                safe(response.totalAmount())
        );
    }

    private static BigDecimal safe(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}