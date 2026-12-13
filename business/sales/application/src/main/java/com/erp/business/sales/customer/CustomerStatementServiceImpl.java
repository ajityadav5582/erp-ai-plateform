package com.erp.business.sales.customer;

import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.dto.CustomerStatementLineResponse;
import com.erp.business.sales.customer.dto.CustomerStatementResponse;
import com.erp.business.sales.customer.infrastructure.persistence.CustomerRepository;
import com.erp.business.sales.invoice.domain.SalesInvoice;
import com.erp.business.sales.invoice.domain.SalesInvoiceStatus;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.business.sales.receipt.domain.CustomerReceipt;
import com.erp.business.sales.receipt.domain.ReceiptStatus;
import com.erp.business.sales.receipt.infrastructure.persistence.CustomerReceiptRepository;
import com.erp.business.sales.salesreturn.domain.ReturnStatus;
import com.erp.business.sales.salesreturn.domain.SalesReturn;
import com.erp.business.sales.salesreturn.infrastructure.persistence.SalesReturnRepository;
import com.erp.business.sales.shared.security.CustomerPermissions;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerStatementServiceImpl implements CustomerStatementService {

    private final CustomerRepository customerRepository;
    private final SalesInvoiceRepository invoiceRepository;
    private final CustomerReceiptRepository receiptRepository;
    private final SalesReturnRepository returnRepository;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Override
    @RequiresPermission(CustomerPermissions.CUSTOMER_VIEW)
    public CustomerStatementResponse getCustomerStatement(
            Long tenantId, Long companyId, Long customerId, LocalDate fromDate, LocalDate toDate) {

        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        if (customerId == null) {
            throw new ValidationException("Customer ID is required");
        }

        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));

        Long selectedBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();
        List<SalesInvoice> invoices;
        List<CustomerReceipt> receipts;
        List<SalesReturn> returns;
        if (selectedBranch != null) {
            invoices = invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch);
            receipts = receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch);
            returns = returnRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch);
        } else {
            invoices = invoiceRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
            receipts = receiptRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
            returns = returnRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
        }

        record RawEntry(LocalDate date, String type, Long id, String docNo, String refNo, String desc,
                        BigDecimal debit, BigDecimal credit) {}

        List<RawEntry> allEntries = new ArrayList<>();

        for (SalesInvoice inv : invoices) {
            if (inv.getStatus() == SalesInvoiceStatus.CANCELLED) {
                continue;
            }
            LocalDate d = inv.getInvoiceDate() != null
                    ? inv.getInvoiceDate()
                    : inv.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate();
            String desc = "Tax Invoice (" + inv.getStatus() + (inv.getSoNumber() != null ? " SO#" + inv.getSoNumber() : "") + ")";
            allEntries.add(new RawEntry(d, "INVOICE", inv.getId(), inv.getInvoiceNumber(), inv.getSoNumber(),
                    desc, inv.getTotalAmount() != null ? inv.getTotalAmount() : ZERO, ZERO));
        }

        for (CustomerReceipt rec : receipts) {
            if (rec.getStatus() == ReceiptStatus.CANCELLED) {
                continue;
            }
            LocalDate d = rec.getReceiptDate() != null
                    ? rec.getReceiptDate()
                    : rec.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate();
            String desc = "Customer Receipt (" + rec.getPaymentMethod() + (rec.getReference() != null ? " Ref#" + rec.getReference() : "") + ")";
            allEntries.add(new RawEntry(d, "RECEIPT", rec.getId(), rec.getReceiptNumber(), rec.getReference(),
                    desc, ZERO, rec.getAmount() != null ? rec.getAmount() : ZERO));
        }

        for (SalesReturn ret : returns) {
            if (ret.getStatus() == ReturnStatus.CANCELLED || ret.getStatus() == ReturnStatus.DRAFT) {
                continue;
            }
            LocalDate d = ret.getReturnDate() != null
                    ? ret.getReturnDate()
                    : ret.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate();
            String desc = "Credit Note / Sales Return (against " + ret.getInvoiceNumber() + ")";
            allEntries.add(new RawEntry(d, "CREDIT_NOTE", ret.getId(), ret.getCreditNoteNumber(), ret.getInvoiceNumber(),
                    desc, ZERO, ret.getTotalAmount() != null ? ret.getTotalAmount() : ZERO));
        }

        allEntries.sort((a, b) -> {
            int dateCmp = a.date().compareTo(b.date());
            if (dateCmp != 0) return dateCmp;
            if ("INVOICE".equals(a.type()) && !"INVOICE".equals(b.type())) return -1;
            if (!"INVOICE".equals(a.type()) && "INVOICE".equals(b.type())) return 1;
            return a.id().compareTo(b.id());
        });

        BigDecimal openingBalance = ZERO;
        BigDecimal totalInvoiced = ZERO;
        BigDecimal totalReceived = ZERO;
        BigDecimal totalReturns = ZERO;

        List<CustomerStatementLineResponse> lines = new ArrayList<>();
        BigDecimal runningBalance = ZERO;

        for (RawEntry entry : allEntries) {
            boolean isBefore = fromDate != null && entry.date().isBefore(fromDate);
            boolean isAfter = toDate != null && entry.date().isAfter(toDate);

            if (isBefore) {
                // Invoices increase customer receivable (+), receipts/returns reduce it (-)
                openingBalance = openingBalance.add(entry.debit()).subtract(entry.credit());
            } else if (!isAfter) {
                if (lines.isEmpty()) {
                    runningBalance = openingBalance;
                }
                runningBalance = runningBalance.add(entry.debit()).subtract(entry.credit());

                totalInvoiced = totalInvoiced.add(entry.debit());
                if ("RECEIPT".equals(entry.type())) {
                    totalReceived = totalReceived.add(entry.credit());
                } else if ("CREDIT_NOTE".equals(entry.type())) {
                    totalReturns = totalReturns.add(entry.credit());
                }

                lines.add(new CustomerStatementLineResponse(
                        entry.date(),
                        entry.type(),
                        entry.id(),
                        entry.docNo(),
                        entry.refNo(),
                        entry.desc(),
                        entry.debit().setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        entry.credit().setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                        runningBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                ));
            }
        }

        if (lines.isEmpty()) {
            runningBalance = openingBalance;
        }

        BigDecimal closingBalance = runningBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new CustomerStatementResponse(
                customer.getId(),
                customer.getCode(),
                customer.getName(),
                customer.getPanNumber(),
                customer.getCurrency() != null ? customer.getCurrency() : "NPR",
                fromDate,
                toDate,
                openingBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalInvoiced.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalReceived.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalReturns.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                closingBalance,
                lines
        );
    }
}
