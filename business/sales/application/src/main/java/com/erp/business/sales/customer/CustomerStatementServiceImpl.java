package com.erp.business.sales.customer;

import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort.PosCheckoutTenderSnapshot;
import com.erp.business.pos.interfaces.integration.PosSalesIntegrationPort.PosUninvoicedCustomerTransactionSnapshot;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.business.sales.customer.domain.Customer;
import com.erp.business.sales.customer.dto.CustomerOverviewResponse;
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
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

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
    private PosSalesIntegrationPort posSalesIntegrationPort;
    private BusinessContextAccessor context;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setPosSalesIntegrationPort(PosSalesIntegrationPort posSalesIntegrationPort) {
        this.posSalesIntegrationPort = posSalesIntegrationPort;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setContext(BusinessContextAccessor context) {
        this.context = context;
    }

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

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    private Long resolveAuthorizedBranch(Long branchId, boolean includeAllBranches) {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(branchId, includeAllBranches);
        }
        if (includeAllBranches) {
            return null;
        }
        return branchId != null ? branchId : BranchReadScope.resolveReadBranchId();
    }

    private Map<Long, PosCheckoutTenderSnapshot> loadPosCheckoutTenders(
            Long tenantId, Long companyId, List<SalesInvoice> invoices) {
        if (posSalesIntegrationPort == null || invoices == null || invoices.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> txIds = invoices.stream()
                .map(SalesInvoice::getPosTransactionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (txIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, PosCheckoutTenderSnapshot> loaded = posSalesIntegrationPort.loadCheckoutTenders(tenantId, companyId, txIds);
        return loaded != null ? loaded : Collections.emptyMap();
    }

    /**
     * Resolves only the actual non-credit tender collected immediately at POS checkout
     * (CASH, CARD, DIGITAL_WALLET, BANK_TRANSFER, FONEPAY, QR, CHEQUE, OTHER, or non-credit SPLIT).
     *
     * <p>Never infers a POS settlement from {@code SalesInvoice.status} or {@code SalesInvoice.paidAmount},
     * which also accumulate later {@code CustomerReceipt} payments already represented on the statement.
     */
    private BigDecimal resolveImmediatePosTender(
            SalesInvoice inv,
            Map<Long, PosCheckoutTenderSnapshot> posTenders) {
        if (inv == null || inv.getPosTransactionId() == null) {
            return ZERO;
        }
        PosCheckoutTenderSnapshot tender = posTenders.get(inv.getPosTransactionId());
        if (tender == null || tender.paymentMethod() == null) {
            return ZERO;
        }
        String method = tender.paymentMethod().trim().toUpperCase(Locale.ROOT);
        if ("CREDIT".equals(method) || "ROOM_CHARGE".equals(method)) {
            return ZERO;
        }
        BigDecimal invTotal = inv.getTotalAmount() != null ? inv.getTotalAmount() : ZERO;
        if ("SPLIT".equals(method)) {
            BigDecimal cash = tender.splitCashAmount() != null ? tender.splitCashAmount() : ZERO;
            BigDecimal digital = tender.splitDigitalAmount() != null ? tender.splitDigitalAmount() : ZERO;
            BigDecimal settled = cash.add(digital);
            if (settled.signum() <= 0) {
                return ZERO;
            }
            return settled.min(invTotal).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal tenderTotal = tender.totalAmount() != null && tender.totalAmount().signum() > 0
                ? tender.totalAmount()
                : invTotal;
        return tenderTotal.min(invTotal).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private record UninvoicedCreditPosEntry(
            PosUninvoicedCustomerTransactionSnapshot tx,
            BigDecimal totalAmount,
            BigDecimal immediateTender,
            BigDecimal creditPortion) {}

    private List<UninvoicedCreditPosEntry> loadUninvoicedCreditPosTransactions(
            Long tenantId,
            Long companyId,
            Long customerId,
            Long selectedBranch,
            List<SalesInvoice> invoices) {
        if (posSalesIntegrationPort == null || customerId == null) {
            return List.of();
        }
        Set<Long> invoicedPosIds = (invoices == null ? List.<SalesInvoice>of() : invoices).stream()
                .filter(inv -> inv.getPosTransactionId() != null && inv.getStatus() != SalesInvoiceStatus.CANCELLED)
                .map(SalesInvoice::getPosTransactionId)
                .collect(Collectors.toSet());

        List<PosUninvoicedCustomerTransactionSnapshot> uninvoiced =
                posSalesIntegrationPort.loadUninvoicedCustomerTransactions(
                        tenantId, companyId, customerId, selectedBranch, invoicedPosIds);
        if (uninvoiced == null || uninvoiced.isEmpty()) {
            return List.of();
        }

        List<UninvoicedCreditPosEntry> entries = new ArrayList<>();
        for (PosUninvoicedCustomerTransactionSnapshot tx : uninvoiced) {
            if (tx == null || tx.paymentMethod() == null) {
                continue;
            }
            BigDecimal total = tx.totalAmount() != null
                    ? tx.totalAmount().setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                    : ZERO;
            if (total.signum() <= 0) {
                continue;
            }
            String method = tx.paymentMethod().trim().toUpperCase(Locale.ROOT);
            BigDecimal immediateTender;
            if ("CREDIT".equals(method) || "ROOM_CHARGE".equals(method)) {
                immediateTender = ZERO;
            } else if ("SPLIT".equals(method)) {
                BigDecimal cash = tx.splitCashAmount() != null ? tx.splitCashAmount() : ZERO;
                BigDecimal digital = tx.splitDigitalAmount() != null ? tx.splitDigitalAmount() : ZERO;
                BigDecimal settled = cash.add(digital);
                immediateTender = settled.signum() > 0
                        ? settled.min(total).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                        : ZERO;
            } else {
                // Non-credit POS settlements (CASH, CARD, DIGITAL_WALLET, etc.) carry 0 AR balance.
                continue;
            }
            BigDecimal creditPortion = total.subtract(immediateTender).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
            if (creditPortion.signum() > 0) {
                entries.add(new UninvoicedCreditPosEntry(tx, total, immediateTender, creditPortion));
            }
        }
        return entries;
    }

    private static boolean isWithinDateRange(LocalDate date, LocalDate fromDate, LocalDate toDate) {
        if (date == null) {
            return fromDate == null && toDate == null;
        }
        if (fromDate != null && date.isBefore(fromDate)) {
            return false;
        }
        if (toDate != null && date.isAfter(toDate)) {
            return false;
        }
        return true;
    }

    @Override
    @RequiresPermission(CustomerPermissions.CUSTOMER_VIEW)
    public CustomerOverviewResponse getCustomerOverview(
            Long tenantId,
            Long companyId,
            Long customerId,
            Long branchId,
            boolean includeAllBranches,
            LocalDate fromDate,
            LocalDate toDate) {

        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        if (customerId == null) {
            throw new ValidationException("Customer ID is required");
        }

        Long selectedBranch = resolveAuthorizedBranch(branchId, includeAllBranches);

        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));

        boolean isHoBranch = selectedBranch != null && isHeadOfficeBranch(tenantId, companyId, selectedBranch);
        List<SalesInvoice> invoices;
        List<CustomerReceipt> receipts;
        if (selectedBranch != null) {
            invoices = isHoBranch
                    ? invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch)
                    : invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(tenantId, companyId, customerId, selectedBranch);
            receipts = isHoBranch
                    ? receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch)
                    : receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(tenantId, companyId, customerId, selectedBranch);
        } else {
            invoices = invoiceRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
            receipts = receiptRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
        }

        Map<Long, PosCheckoutTenderSnapshot> posTenders = loadPosCheckoutTenders(tenantId, companyId, invoices);

        BigDecimal totalInvoiced = ZERO;
        BigDecimal totalReceived = ZERO;
        BigDecimal openBalance = ZERO;

        for (SalesInvoice inv : invoices) {
            if (inv.getStatus() == SalesInvoiceStatus.CANCELLED || inv.getStatus() == SalesInvoiceStatus.DRAFT) {
                continue;
            }
            LocalDate invDate = inv.getInvoiceDate() != null
                    ? inv.getInvoiceDate()
                    : (inv.getCreatedAt() != null ? inv.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate() : null);

            if (isWithinDateRange(invDate, fromDate, toDate)) {
                if (inv.getTotalAmount() != null) {
                    totalInvoiced = totalInvoiced.add(inv.getTotalAmount());
                }
                BigDecimal posImmediateTender = resolveImmediatePosTender(inv, posTenders);
                if (posImmediateTender.signum() > 0) {
                    totalReceived = totalReceived.add(posImmediateTender);
                }
            }

            if ((inv.getStatus() == SalesInvoiceStatus.ISSUED || inv.getStatus() == SalesInvoiceStatus.PARTIALLY_PAID)
                    && inv.getBalanceAmount() != null && inv.getBalanceAmount().signum() > 0) {
                openBalance = openBalance.add(inv.getBalanceAmount());
            }
        }

        List<UninvoicedCreditPosEntry> uninvoicedPosEntries =
                loadUninvoicedCreditPosTransactions(tenantId, companyId, customerId, selectedBranch, invoices);
        for (UninvoicedCreditPosEntry posEntry : uninvoicedPosEntries) {
            LocalDate txDate = posEntry.tx().transactionDate();
            if (isWithinDateRange(txDate, fromDate, toDate)) {
                totalInvoiced = totalInvoiced.add(posEntry.totalAmount());
                if (posEntry.immediateTender().signum() > 0) {
                    totalReceived = totalReceived.add(posEntry.immediateTender());
                }
            }
            openBalance = openBalance.add(posEntry.creditPortion());
        }

        BigDecimal unallocatedAdvance = ZERO;
        BigDecimal pendingChequesAmount = ZERO;
        int pendingChequesCount = 0;

        for (CustomerReceipt rec : receipts) {
            LocalDate recDate = rec.getReceiptDate() != null
                    ? rec.getReceiptDate()
                    : (rec.getCreatedAt() != null ? rec.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate() : null);

            if (rec.getStatus() == ReceiptStatus.POSTED) {
                if (isWithinDateRange(recDate, fromDate, toDate) && rec.getAmount() != null) {
                    totalReceived = totalReceived.add(rec.getAmount());
                }
                if (rec.getUnallocatedAmount() != null && rec.getUnallocatedAmount().signum() > 0) {
                    unallocatedAdvance = unallocatedAdvance.add(rec.getUnallocatedAmount());
                }
            } else if (rec.getStatus() == ReceiptStatus.PENDING_CLEARANCE) {
                if (rec.getAmount() != null) {
                    pendingChequesAmount = pendingChequesAmount.add(rec.getAmount());
                }
                pendingChequesCount++;
            }
        }

        BigDecimal scaledTotalInvoiced = totalInvoiced.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal scaledTotalReceived = totalReceived.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal scaledOpenBalance = openBalance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal scaledUnallocatedAdvance = unallocatedAdvance.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal scaledPendingChequesAmount = pendingChequesAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal availableCredit = (customer.getCreditLimit() != null && customer.getCreditLimit().signum() > 0)
                ? customer.getCreditLimit().subtract(scaledOpenBalance).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
                : null;

        return new CustomerOverviewResponse(
                customer.getId(),
                customer.getName(),
                customer.getCode(),
                customer.getType(),
                customer.getPanNumber(),
                customer.getVatRegistered(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getAddress(),
                customer.getCreditLimit(),
                customer.getPaymentTermsDays(),
                customer.getCurrency() != null ? customer.getCurrency() : "NPR",
                customer.getIsActive(),
                selectedBranch,
                includeAllBranches && selectedBranch == null,
                fromDate,
                toDate,
                scaledTotalInvoiced,
                scaledTotalReceived,
                scaledOpenBalance,
                scaledUnallocatedAdvance,
                availableCredit,
                scaledPendingChequesAmount,
                pendingChequesCount
        );
    }

    @Override
    @RequiresPermission(CustomerPermissions.CUSTOMER_VIEW)
    public CustomerStatementResponse getCustomerStatement(
            Long tenantId, Long companyId, Long customerId, LocalDate fromDate, LocalDate toDate) {
        return getCustomerStatement(tenantId, companyId, customerId, fromDate, toDate, null, false);
    }

    @Override
    @RequiresPermission(CustomerPermissions.CUSTOMER_VIEW)
    public CustomerStatementResponse getCustomerStatement(
            Long tenantId,
            Long companyId,
            Long customerId,
            LocalDate fromDate,
            LocalDate toDate,
            Long branchId,
            boolean includeAllBranches) {

        if (tenantId == null || companyId == null) {
            throw new ValidationException("Tenant and company scope are required");
        }
        if (customerId == null) {
            throw new ValidationException("Customer ID is required");
        }

        Long selectedBranch = resolveAuthorizedBranch(branchId, includeAllBranches);

        Customer customer = customerRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + customerId));

        boolean isHoBranch = selectedBranch != null && isHeadOfficeBranch(tenantId, companyId, selectedBranch);
        List<SalesInvoice> invoices;
        List<CustomerReceipt> receipts;
        List<SalesReturn> returns;
        if (selectedBranch != null) {
            invoices = isHoBranch
                    ? invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch)
                    : invoiceRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(tenantId, companyId, customerId, selectedBranch);
            receipts = isHoBranch
                    ? receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch)
                    : receiptRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(tenantId, companyId, customerId, selectedBranch);
            returns = isHoBranch
                    ? returnRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchOrNull(tenantId, companyId, customerId, selectedBranch)
                    : returnRepository.findByTenantIdAndCompanyIdAndCustomerIdAndBranchId(tenantId, companyId, customerId, selectedBranch);
        } else {
            invoices = invoiceRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
            receipts = receiptRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
            returns = returnRepository.findByTenantIdAndCompanyIdAndCustomerId(tenantId, companyId, customerId);
        }

        Map<Long, PosCheckoutTenderSnapshot> posTenders = loadPosCheckoutTenders(tenantId, companyId, invoices);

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

            BigDecimal posImmediateTender = resolveImmediatePosTender(inv, posTenders);
            if (posImmediateTender.signum() > 0) {
                PosCheckoutTenderSnapshot tender = posTenders.get(inv.getPosTransactionId());
                String posDocNo = (tender != null && tender.transactionNumber() != null && !tender.transactionNumber().isBlank())
                        ? tender.transactionNumber()
                        : "POS-" + inv.getPosTransactionId();
                String tenderLabel = (tender != null && tender.paymentMethod() != null)
                        ? " (" + tender.paymentMethod() + ")"
                        : "";
                allEntries.add(new RawEntry(d, "POS_PAYMENT", inv.getId(),
                        posDocNo, inv.getInvoiceNumber(),
                        "POS payment settled at checkout" + tenderLabel, ZERO, posImmediateTender));
            }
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

        List<UninvoicedCreditPosEntry> uninvoicedPosEntries =
                loadUninvoicedCreditPosTransactions(tenantId, companyId, customerId, selectedBranch, invoices);
        for (UninvoicedCreditPosEntry posEntry : uninvoicedPosEntries) {
            PosUninvoicedCustomerTransactionSnapshot tx = posEntry.tx();
            LocalDate d = tx.transactionDate() != null ? tx.transactionDate() : LocalDate.now();
            String docNo = tx.transactionNumber() != null && !tx.transactionNumber().isBlank()
                    ? tx.transactionNumber()
                    : "POS-" + tx.transactionId();
            String desc = "POS Credit Sale (" + tx.paymentMethod() + ")";
            allEntries.add(new RawEntry(d, "POS_CREDIT", tx.transactionId(), docNo, null,
                    desc, posEntry.totalAmount(), ZERO));

            if (posEntry.immediateTender().signum() > 0) {
                allEntries.add(new RawEntry(d, "POS_PAYMENT", tx.transactionId(), docNo, null,
                        "POS payment settled at checkout (" + tx.paymentMethod() + ")",
                        ZERO, posEntry.immediateTender()));
            }
        }

        allEntries.sort((a, b) -> {
            int dateCmp = a.date().compareTo(b.date());
            if (dateCmp != 0) return dateCmp;
            boolean aDebit = "INVOICE".equals(a.type()) || "POS_CREDIT".equals(a.type());
            boolean bDebit = "INVOICE".equals(b.type()) || "POS_CREDIT".equals(b.type());
            if (aDebit && !bDebit) return -1;
            if (!aDebit && bDebit) return 1;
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
                if ("RECEIPT".equals(entry.type()) || "POS_PAYMENT".equals(entry.type())) {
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
