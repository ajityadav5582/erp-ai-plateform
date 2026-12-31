package com.erp.business.finance.application.pdc;

import com.erp.business.finance.application.pdc.PdcDtos.BouncePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CancelPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.ClearPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.CreatePdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.DepositPdcRequest;
import com.erp.business.finance.application.pdc.PdcDtos.PdcChequeResponse;
import com.erp.business.finance.application.pdc.PdcDtos.PdcPageResponse;
import com.erp.business.finance.application.pdc.PdcDtos.PdcSummaryResponse;
import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.AccountClassification;
import com.erp.business.finance.domain.AccountGroup;
import com.erp.business.finance.domain.AccountRootType;
import com.erp.business.finance.domain.CompanyFinanceConfig;
import com.erp.business.finance.domain.JournalVoucher;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.domain.SubledgerType;
import com.erp.business.finance.domain.pdc.PdcCheque;
import com.erp.business.finance.domain.pdc.PdcDirection;
import com.erp.business.finance.domain.pdc.PdcPartyType;
import com.erp.business.finance.domain.pdc.PdcSourceType;
import com.erp.business.finance.domain.pdc.PdcStatus;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.CompanyFinanceConfigRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.business.finance.service.ChartOfAccountsService;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.event.PdcChequeBouncedEvent;
import com.erp.platform.shared.event.PdcChequeRecordedEvent;
import com.erp.platform.shared.event.PdcStatusSyncEvent;
import com.erp.platform.shared.numbering.DocumentNumberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
@RequiredArgsConstructor
public class PdcServiceImpl implements PdcService {

    private static final ZoneId KTM_ZONE = ZoneId.of("Asia/Kathmandu");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final PdcChequeRepository pdcRepository;
    private final CompanyFinanceConfigRepository configRepository;
    private final AccountRepository accountRepository;
    private final AccountGroupRepository accountGroupRepository;
    private final JournalVoucherRepository voucherRepository;
    private final DocumentNumberService documentNumberService;
    private final ChartOfAccountsService coaService;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final ApplicationEventPublisher eventPublisher;

    private BranchScopeGuard branchScopeGuard;
    private BusinessContextAccessor businessContextAccessor;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Autowired(required = false)
    public void setBusinessContextAccessor(BusinessContextAccessor businessContextAccessor) {
        this.businessContextAccessor = businessContextAccessor;
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public PdcPageResponse listPdcs(
            Long tenantId,
            Long companyId,
            PdcDirection direction,
            PdcStatus status,
            String dueFilter,
            String search,
            Long branchId,
            boolean includeAllBranches,
            int page,
            int size
    ) {
        Long resolvedBranchId = resolveReadBranch(branchId, includeAllBranches);
        LocalDate today = LocalDate.now(KTM_ZONE);
        LocalDate upcomingLimit = today.plusDays(7);
        String normalizedDue = dueFilter != null ? dueFilter.trim().toUpperCase(Locale.ROOT) : "ALL";
        String query = search != null && !search.isBlank() ? search.trim().toLowerCase(Locale.ROOT) : null;

        List<PdcCheque> filtered = pdcRepository.findAll((root, cq, cb) -> {
                    var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
                    predicates.add(cb.equal(root.get("tenantId"), tenantId));
                    predicates.add(cb.equal(root.get("companyId"), companyId));
                    if (resolvedBranchId != null) {
                        predicates.add(cb.equal(root.get("branchId"), resolvedBranchId));
                    }
                    if (direction != null) {
                        predicates.add(cb.equal(root.get("direction"), direction));
                    }
                    if (status != null) {
                        predicates.add(cb.equal(root.get("status"), status));
                    }
                    return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
                }).stream()
                .filter(p -> matchesDueFilter(p, normalizedDue, today, upcomingLimit))
                .filter(p -> query == null || matchesSearch(p, query))
                .sorted(Comparator.comparing(PdcCheque::getChequeDate)
                        .thenComparing(Comparator.comparing(PdcCheque::getId).reversed()))
                .toList();

        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        int totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        int fromIdx = Math.min(safePage * safeSize, totalElements);
        int toIdx = Math.min(fromIdx + safeSize, totalElements);
        List<PdcCheque> pageSlice = filtered.subList(fromIdx, toIdx);

        Map<Long, Account> accountCache = loadAccountMap(tenantId, companyId, pageSlice);
        Map<Long, String> voucherNumbers = loadVoucherNumberMap(tenantId, companyId, pageSlice);

        List<PdcChequeResponse> items = pageSlice.stream()
                .map(p -> toResponse(p, today, accountCache, voucherNumbers))
                .toList();

        return new PdcPageResponse(items, safePage, safeSize, totalElements, totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public PdcSummaryResponse getSummary(Long tenantId, Long companyId, Long branchId, boolean includeAllBranches) {
        Long resolvedBranchId = resolveReadBranch(branchId, includeAllBranches);
        LocalDate today = LocalDate.now(KTM_ZONE);
        LocalDate upcomingLimit = today.plusDays(7);

        List<PdcCheque> active = pdcRepository.findByTenantIdAndCompanyIdAndStatusIn(
                        tenantId, companyId, List.of(PdcStatus.PENDING, PdcStatus.DEPOSITED)).stream()
                .filter(p -> resolvedBranchId == null || resolvedBranchId.equals(p.getBranchId()))
                .toList();

        long dueTodayCount = 0;
        BigDecimal dueTodayAmount = ZERO;
        long overdueCount = 0;
        BigDecimal overdueAmount = ZERO;
        long upcomingCount = 0;
        BigDecimal upcomingAmount = ZERO;
        long pendingRecCount = 0;
        BigDecimal pendingRecAmount = ZERO;
        long pendingIssCount = 0;
        BigDecimal pendingIssAmount = ZERO;
        long depositedCount = 0;
        BigDecimal depositedAmount = ZERO;

        for (PdcCheque p : active) {
            BigDecimal amt = safeMoney(p.getAmount());
            if (p.getChequeDate().isBefore(today)) {
                overdueCount++;
                overdueAmount = overdueAmount.add(amt);
            } else if (p.getChequeDate().isEqual(today)) {
                dueTodayCount++;
                dueTodayAmount = dueTodayAmount.add(amt);
            } else if (!p.getChequeDate().isAfter(upcomingLimit)) {
                upcomingCount++;
                upcomingAmount = upcomingAmount.add(amt);
            }

            if (p.getStatus() == PdcStatus.PENDING && p.getDirection() == PdcDirection.RECEIVED) {
                pendingRecCount++;
                pendingRecAmount = pendingRecAmount.add(amt);
            } else if (p.getStatus() == PdcStatus.PENDING && p.getDirection() == PdcDirection.ISSUED) {
                pendingIssCount++;
                pendingIssAmount = pendingIssAmount.add(amt);
            } else if (p.getStatus() == PdcStatus.DEPOSITED) {
                depositedCount++;
                depositedAmount = depositedAmount.add(amt);
            }
        }

        return new PdcSummaryResponse(
                dueTodayCount, dueTodayAmount,
                overdueCount, overdueAmount,
                upcomingCount, upcomingAmount,
                pendingRecCount, pendingRecAmount,
                pendingIssCount, pendingIssAmount,
                depositedCount, depositedAmount
        );
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public PdcChequeResponse createStandalone(Long tenantId, Long companyId, CreatePdcRequest request, String actor) {
        Long branchId = resolveWritableBranch(request.branchId());
        LocalDate recordDate = request.recordDate() != null ? request.recordDate() : LocalDate.now(KTM_ZONE);
        Long fiscalYearId = resolveWritableFiscalYearId(tenantId, companyId, recordDate);

        Account depositAccount = null;
        if (request.depositAccountId() != null) {
            depositAccount = resolveBankAccount(tenantId, companyId, request.depositAccountId(), null);
        }

        PdcCheque pdc = PdcCheque.create(
                tenantId, companyId, branchId, fiscalYearId,
                request.direction(), PdcSourceType.STANDALONE, null,
                request.chequeNumber(), request.chequeDate(),
                request.drawerBankName(), request.bankBranch(),
                request.partyType(), request.partyId(), request.partyName(),
                depositAccount != null ? depositAccount.getId() : null,
                request.amount(), request.remarks(), actor
        );
        PdcCheque saved = pdcRepository.save(pdc);

        JournalVoucher holdingVoucher = postHoldingVoucher(
                saved, BigDecimal.ZERO, recordDate, null, actor);
        saved.setPdcVoucherId(holdingVoucher.getId());
        saved = pdcRepository.save(saved);

        return toSingleResponse(saved);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public PdcChequeResponse depositPdc(Long tenantId, Long companyId, Long pdcId, DepositPdcRequest request, String actor) {
        PdcCheque pdc = lockPdc(tenantId, companyId, pdcId);
        assertPdcBranchAccess(pdc);
        LocalDate depositDate = request != null && request.depositDate() != null
                ? request.depositDate() : LocalDate.now(KTM_ZONE);
        assertFiscalYearWritable(tenantId, companyId, pdc.getFiscalYearId(), depositDate);

        CompanyFinanceConfig config = getOrCreateConfig(tenantId, companyId);
        Account bank = resolveBankAccount(
                tenantId, companyId,
                request != null ? request.depositAccountId() : null,
                pdc.getDepositAccountId() != null ? pdc.getDepositAccountId()
                        : (config.getDefaultBankAccount() != null ? config.getDefaultBankAccount().getId() : null)
        );
        if (bank == null) {
            throw new ValidationException("A bank account is required to mark a PDC as deposited");
        }

        try {
            pdc.markDeposited(
                    bank.getId(),
                    depositDate.atStartOfDay(KTM_ZONE).toInstant(),
                    request != null ? request.remarks() : null,
                    actor
            );
        } catch (IllegalStateException ex) {
            throw new ConflictException(ex.getMessage());
        }

        PdcCheque saved = pdcRepository.save(pdc);
        publishSyncIfLinked(saved, "DEPOSITED", depositDate, null, actor);
        return toSingleResponse(saved);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_POST)
    public PdcChequeResponse clearPdc(Long tenantId, Long companyId, Long pdcId, ClearPdcRequest request, String actor) {
        PdcCheque pdc = lockPdc(tenantId, companyId, pdcId);
        assertPdcBranchAccess(pdc);
        LocalDate clearDate = request != null && request.clearDate() != null
                ? request.clearDate() : LocalDate.now(KTM_ZONE);
        assertFiscalYearWritable(tenantId, companyId, pdc.getFiscalYearId(), clearDate);

        PdcCheque cleared = doClearPdc(
                pdc,
                request != null ? request.depositAccountId() : null,
                clearDate,
                request != null ? request.remarks() : null,
                true,
                actor
        );
        return toSingleResponse(cleared);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CANCEL)
    public PdcChequeResponse bouncePdc(Long tenantId, Long companyId, Long pdcId, BouncePdcRequest request, String actor) {
        PdcCheque pdc = lockPdc(tenantId, companyId, pdcId);
        assertPdcBranchAccess(pdc);
        LocalDate bounceDate = request.bounceDate() != null ? request.bounceDate() : LocalDate.now(KTM_ZONE);
        assertFiscalYearWritable(tenantId, companyId, pdc.getFiscalYearId(), bounceDate);

        PdcCheque bounced = doBouncePdc(
                pdc,
                request.bounceReason(),
                request.bounceCharges(),
                bounceDate,
                true,
                actor
        );
        return toSingleResponse(bounced);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CANCEL)
    public PdcChequeResponse cancelPdc(Long tenantId, Long companyId, Long pdcId, CancelPdcRequest request, String actor) {
        PdcCheque pdc = lockPdc(tenantId, companyId, pdcId);
        assertPdcBranchAccess(pdc);
        LocalDate cancelDate = request != null && request.cancelDate() != null
                ? request.cancelDate() : LocalDate.now(KTM_ZONE);
        assertFiscalYearWritable(tenantId, companyId, pdc.getFiscalYearId(), cancelDate);

        if (pdc.getStatus() != PdcStatus.PENDING) {
            throw new ConflictException("Only PENDING PDC can be cancelled (current status: " + pdc.getStatus() + ")");
        }
        String reason = request != null && request.reason() != null && !request.reason().isBlank()
                ? request.reason().trim() : "Cancelled";

        JournalVoucher reversalVoucher = postReversalVoucher(
                pdc, cancelDate, "PDC Cancelled: " + pdc.getChequeNumber() + " (" + reason + ")",
                BigDecimal.ZERO, actor);

        try {
            pdc.markCancelled(reason, reversalVoucher.getId(), actor);
        } catch (IllegalStateException ex) {
            throw new ConflictException(ex.getMessage());
        }

        PdcCheque saved = pdcRepository.save(pdc);
        publishSyncIfLinked(saved, "CANCELLED", cancelDate, reason, actor);
        return toSingleResponse(saved);
    }

    @Override
    @Transactional
    public void recordFromOperationalEvent(PdcChequeRecordedEvent event) {
        if (event == null || event.tenantId() == null || event.companyId() == null || event.sourceId() == null) {
            return;
        }
        PdcSourceType sourceType = PdcSourceType.valueOf(event.sourceType());
        Optional<PdcCheque> existing = pdcRepository.findByTenantIdAndCompanyIdAndSourceTypeAndSourceId(
                event.tenantId(), event.companyId(), sourceType, event.sourceId());
        if (existing.isPresent()) {
            log.debug("PDC already registered for {} #{}; skipping duplicate.", sourceType, event.sourceId());
            return;
        }

        PdcDirection direction = PdcDirection.valueOf(event.direction());
        PdcPartyType partyType = PdcPartyType.valueOf(event.partyType());
        LocalDate recordDate = event.recordDate() != null ? event.recordDate() : LocalDate.now(KTM_ZONE);
        Long fyId = resolveWritableFiscalYearId(event.tenantId(), event.companyId(), recordDate, event.fiscalYearId());

        Long bankId = parseBankAccountId(event.tenantId(), event.companyId(), event.depositBankAccountId());
        String chequeNo = (event.chequeNumber() != null && !event.chequeNumber().isBlank())
                ? event.chequeNumber().trim()
                : (event.sourceNumber() != null ? event.sourceNumber() : "PDC-" + event.sourceId());

        PdcCheque pdc = PdcCheque.create(
                event.tenantId(), event.companyId(), event.branchId(), fyId,
                direction, sourceType, event.sourceId(),
                chequeNo, event.chequeDate() != null ? event.chequeDate() : recordDate,
                event.drawerBankName(), null,
                partyType, event.partyId(), event.partyName(),
                bankId, event.amount(),
                event.sourceNumber() != null ? "Source: " + event.sourceNumber() : null,
                event.actor()
        );
        PdcCheque saved = pdcRepository.save(pdc);

        BigDecimal unallocated = event.unallocatedAdvanceAmount() != null
                ? event.unallocatedAdvanceAmount() : BigDecimal.ZERO;
        JournalVoucher holdingVoucher = postHoldingVoucher(
                saved, unallocated, recordDate, event.sourceNumber(), event.actor());
        saved.setPdcVoucherId(holdingVoucher.getId());
        pdcRepository.save(saved);
    }

    @Override
    @Transactional
    public boolean clearFromSourceEventIfPresent(
            Long tenantId,
            Long companyId,
            PdcSourceType sourceType,
            Long sourceId,
            LocalDate clearDate,
            String bankAccountIdOrCode,
            String actor
    ) {
        if (tenantId == null || companyId == null || sourceType == null || sourceId == null) {
            return false;
        }
        Optional<PdcCheque> opt = pdcRepository.findBySourceForUpdate(tenantId, companyId, sourceType, sourceId);
        if (opt.isEmpty()) {
            return false;
        }
        PdcCheque pdc = opt.get();
        if (pdc.getStatus() == PdcStatus.CLEARED) {
            return true;
        }
        if (pdc.getStatus() != PdcStatus.PENDING && pdc.getStatus() != PdcStatus.DEPOSITED) {
            return false;
        }
        Long reqBankId = parseBankAccountId(tenantId, companyId, bankAccountIdOrCode);
        doClearPdc(
                pdc,
                reqBankId,
                clearDate != null ? clearDate : LocalDate.now(KTM_ZONE),
                null,
                false,
                actor
        );
        return true;
    }

    @Override
    @Transactional
    public void bounceFromSourceEvent(PdcChequeBouncedEvent event) {
        if (event == null || event.tenantId() == null || event.companyId() == null || event.sourceId() == null) {
            return;
        }
        PdcSourceType sourceType = PdcSourceType.valueOf(event.sourceType());
        Optional<PdcCheque> opt = pdcRepository.findBySourceForUpdate(
                event.tenantId(), event.companyId(), sourceType, event.sourceId());
        if (opt.isEmpty()) {
            return;
        }
        PdcCheque pdc = opt.get();
        if (pdc.getStatus() == PdcStatus.BOUNCED || pdc.getStatus() == PdcStatus.CANCELLED) {
            return;
        }
        if (pdc.getStatus() == PdcStatus.CLEARED) {
            // Reversal of a previously cleared receipt is handled by CustomerReceiptCancelledEvent; mark status aligned cleanly.
            pdc.setStatus(PdcStatus.BOUNCED);
            pdc.setBounceReason(event.reason());
            pdc.setBouncedAt(Instant.now());
            pdcRepository.save(pdc);
            return;
        }
        doBouncePdc(
                pdc,
                event.reason() != null && !event.reason().isBlank() ? event.reason() : "Cheque bounced",
                event.bounceCharges(),
                event.actionDate() != null ? event.actionDate() : LocalDate.now(KTM_ZONE),
                false,
                event.actor()
        );
    }

    private PdcCheque doClearPdc(
            PdcCheque pdc,
            Long requestedBankAccountId,
            LocalDate clearDate,
            String remarks,
            boolean emitSyncEvent,
            String actor
    ) {
        if (pdc.getStatus() != PdcStatus.PENDING && pdc.getStatus() != PdcStatus.DEPOSITED) {
            throw new ConflictException(
                    "PDC " + pdc.getChequeNumber() + " cannot be cleared in status " + pdc.getStatus());
        }
        Long tenantId = pdc.getTenantId();
        Long companyId = pdc.getCompanyId();
        CompanyFinanceConfig config = getOrCreateConfig(tenantId, companyId);
        PdcAccounts pdcAccounts = ensurePdcAccounts(tenantId, companyId, config);

        Account bankAccount = resolveBankAccount(
                tenantId, companyId,
                requestedBankAccountId,
                pdc.getDepositAccountId() != null ? pdc.getDepositAccountId()
                        : (config.getDefaultBankAccount() != null ? config.getDefaultBankAccount().getId() : null)
        );
        if (bankAccount == null) {
            throw new ValidationException("Bank account must be mapped before clearing a PDC");
        }

        Long fyId = resolveFiscalYearId(tenantId, companyId, pdc.getFiscalYearId(), clearDate);
        String periodKey = resolveFiscalPeriodKey(tenantId, companyId, fyId, clearDate);
        String prefix = pdc.getDirection() == PdcDirection.RECEIVED ? "RV-" : "PV-";
        String voucherNo = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, prefix + periodKey + "-");

        JournalVoucherType type = pdc.getDirection() == PdcDirection.RECEIVED
                ? JournalVoucherType.RECEIPT
                : JournalVoucherType.PAYMENT;

        String narration = (pdc.getDirection() == PdcDirection.RECEIVED ? "PDC Cleared (Received): " : "PDC Cleared (Issued): ")
                + pdc.getChequeNumber() + " — " + pdc.getPartyName();

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNo, type, clearDate, fyId, pdc.getBranchId(),
                narration, "FINANCE_PDC", "PDC-" + pdc.getId() + "-CLEAR"
        );

        SubledgerType subType = toSubledgerType(pdc.getPartyType());
        if (pdc.getDirection() == PdcDirection.RECEIVED) {
            JournalVoucherLine bankDebit = JournalVoucherLine.ofDebit(
                    1, bankAccount, pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "PDC deposited & cleared #" + pdc.getChequeNumber(), pdc.getChequeNumber());
            bankDebit.assignBankReference(pdc.getChequeNumber());
            voucher.addLine(bankDebit);

            voucher.addLine(JournalVoucherLine.ofCredit(
                    2, pdcAccounts.pdcReceivable(), pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "Clear Cheques in Hand #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
        } else {
            voucher.addLine(JournalVoucherLine.ofDebit(
                    1, pdcAccounts.pdcPayable(), pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "Clear PDC Payable #" + pdc.getChequeNumber(), pdc.getChequeNumber()));

            JournalVoucherLine bankCredit = JournalVoucherLine.ofCredit(
                    2, bankAccount, pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "PDC cheque paid by bank #" + pdc.getChequeNumber(), pdc.getChequeNumber());
            bankCredit.assignBankReference(pdc.getChequeNumber());
            voucher.addLine(bankCredit);
        }

        voucher.post(actor != null ? actor : "pdc-system");
        JournalVoucher savedVoucher = voucherRepository.save(voucher);

        if (remarks != null && !remarks.isBlank()) {
            pdc.setRemarks(pdc.getRemarks() == null ? remarks.trim() : pdc.getRemarks() + " | " + remarks.trim());
        }
        pdc.markCleared(
                bankAccount.getId(),
                savedVoucher.getId(),
                clearDate.atStartOfDay(KTM_ZONE).toInstant(),
                actor
        );
        PdcCheque saved = pdcRepository.save(pdc);

        if (emitSyncEvent) {
            publishSyncIfLinked(saved, "CLEARED", clearDate, null, actor);
        }
        return saved;
    }

    private PdcCheque doBouncePdc(
            PdcCheque pdc,
            String reason,
            BigDecimal bounceCharges,
            LocalDate bounceDate,
            boolean emitSyncEvent,
            String actor
    ) {
        if (pdc.getStatus() != PdcStatus.PENDING && pdc.getStatus() != PdcStatus.DEPOSITED) {
            throw new ConflictException(
                    "PDC " + pdc.getChequeNumber() + " cannot be bounced in status " + pdc.getStatus());
        }
        BigDecimal safeCharges = bounceCharges != null && bounceCharges.signum() > 0
                ? bounceCharges.setScale(2, RoundingMode.HALF_UP) : ZERO;

        JournalVoucher bounceVoucher = postReversalVoucher(
                pdc, bounceDate,
                "PDC Bounced: " + pdc.getChequeNumber() + " (" + reason.trim() + ")",
                safeCharges, actor);

        pdc.markBounced(
                reason,
                safeCharges,
                bounceVoucher.getId(),
                bounceDate.atStartOfDay(KTM_ZONE).toInstant(),
                actor
        );
        PdcCheque saved = pdcRepository.save(pdc);
        if (emitSyncEvent) {
            publishSyncIfLinked(saved, "BOUNCED", bounceDate, reason.trim(), actor);
        }
        return saved;
    }

    private JournalVoucher postHoldingVoucher(
            PdcCheque pdc,
            BigDecimal unallocatedAdvanceAmount,
            LocalDate recordDate,
            String sourceRefOverride,
            String actor
    ) {
        Long tenantId = pdc.getTenantId();
        Long companyId = pdc.getCompanyId();
        CompanyFinanceConfig config = getOrCreateConfig(tenantId, companyId);
        PdcAccounts pdcAccounts = ensurePdcAccounts(tenantId, companyId, config);

        Long fyId = resolveFiscalYearId(tenantId, companyId, pdc.getFiscalYearId(), recordDate);
        String periodKey = resolveFiscalPeriodKey(tenantId, companyId, fyId, recordDate);
        String voucherNo = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, "JV-" + periodKey + "-");

        String ref = sourceRefOverride != null ? sourceRefOverride : "PDC-" + pdc.getId();
        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNo, JournalVoucherType.JOURNAL, recordDate, fyId, pdc.getBranchId(),
                "PDC Recorded (" + pdc.getDirection() + "): " + pdc.getChequeNumber() + " — " + pdc.getPartyName(),
                "FINANCE_PDC", ref
        );

        SubledgerType subType = toSubledgerType(pdc.getPartyType());
        int lineNo = 1;

        if (pdc.getDirection() == PdcDirection.RECEIVED) {
            Account receivable = config.getDefaultReceivableAccount();
            if (receivable == null) {
                throw new ValidationException("Default Accounts Receivable account is not configured");
            }
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, pdcAccounts.pdcReceivable(), pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "PDC received in hand #" + pdc.getChequeNumber(), pdc.getChequeNumber()));

            BigDecimal unallocated = unallocatedAdvanceAmount != null
                    ? unallocatedAdvanceAmount.max(BigDecimal.ZERO).min(pdc.getAmount())
                    : BigDecimal.ZERO;
            BigDecimal allocated = pdc.getAmount().subtract(unallocated);
            if (allocated.signum() > 0) {
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, receivable, allocated,
                        subType, pdc.getPartyId(), pdc.getPartyName(),
                        "PDC against receivable #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
            }
            if (unallocated.signum() > 0) {
                Account adv = resolveCustomerAdvanceAccount(tenantId, companyId, config, receivable);
                voucher.addLine(JournalVoucherLine.ofCredit(
                        lineNo++, adv, unallocated,
                        subType, pdc.getPartyId(), pdc.getPartyName(),
                        "PDC customer advance #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
            }
        } else {
            Account payable = config.getDefaultPayableAccount();
            if (payable == null) {
                throw new ValidationException("Default Accounts Payable account is not configured");
            }
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, payable, pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "PDC issued against payable #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, pdcAccounts.pdcPayable(), pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "Post-dated cheque issued #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
        }

        voucher.post(actor != null ? actor : "pdc-system");
        return voucherRepository.save(voucher);
    }

    private JournalVoucher postReversalVoucher(
            PdcCheque pdc,
            LocalDate date,
            String narration,
            BigDecimal bounceCharges,
            String actor
    ) {
        Long tenantId = pdc.getTenantId();
        Long companyId = pdc.getCompanyId();
        CompanyFinanceConfig config = getOrCreateConfig(tenantId, companyId);
        PdcAccounts pdcAccounts = ensurePdcAccounts(tenantId, companyId, config);

        Long fyId = resolveFiscalYearId(tenantId, companyId, pdc.getFiscalYearId(), date);
        String periodKey = resolveFiscalPeriodKey(tenantId, companyId, fyId, date);
        String voucherNo = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, "JV-" + periodKey + "-");

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNo, JournalVoucherType.JOURNAL, date, fyId, pdc.getBranchId(),
                narration, "FINANCE_PDC", "PDC-" + pdc.getId() + "-REV"
        );

        SubledgerType subType = toSubledgerType(pdc.getPartyType());
        int lineNo = 1;
        Account bank = resolveBankAccount(
                tenantId, companyId, pdc.getDepositAccountId(),
                config.getDefaultBankAccount() != null ? config.getDefaultBankAccount().getId() : null);

        if (pdc.getDirection() == PdcDirection.RECEIVED) {
            Account receivable = config.getDefaultReceivableAccount();
            if (receivable == null) {
                throw new ValidationException("Default Accounts Receivable account is not configured");
            }
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, receivable, pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    narration, pdc.getChequeNumber()));
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, pdcAccounts.pdcReceivable(), pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "Reverse PDC Receivable #" + pdc.getChequeNumber(), pdc.getChequeNumber()));

            if (bounceCharges != null && bounceCharges.signum() > 0) {
                if (bank == null) {
                    throw new ValidationException("A Bank account is required to post cheque bounce charges");
                }
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, receivable, bounceCharges,
                        subType, pdc.getPartyId(), pdc.getPartyName(),
                        "Cheque bounce charges recoverable #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
                JournalVoucherLine bankChargeCredit = JournalVoucherLine.ofCredit(
                        lineNo++, bank, bounceCharges,
                        subType, pdc.getPartyId(), pdc.getPartyName(),
                        "Bank cheque bounce fee #" + pdc.getChequeNumber(), pdc.getChequeNumber());
                bankChargeCredit.assignBankReference(pdc.getChequeNumber());
                voucher.addLine(bankChargeCredit);
            }
        } else {
            Account payable = config.getDefaultPayableAccount();
            if (payable == null) {
                throw new ValidationException("Default Accounts Payable account is not configured");
            }
            voucher.addLine(JournalVoucherLine.ofDebit(
                    lineNo++, pdcAccounts.pdcPayable(), pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    "Reverse PDC Payable #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
            voucher.addLine(JournalVoucherLine.ofCredit(
                    lineNo++, payable, pdc.getAmount(),
                    subType, pdc.getPartyId(), pdc.getPartyName(),
                    narration, pdc.getChequeNumber()));

            if (bounceCharges != null && bounceCharges.signum() > 0) {
                if (bank == null) {
                    throw new ValidationException("A Bank account is required to post cheque bounce charges");
                }
                Account expense = resolveBankChargeExpenseAccount(tenantId, companyId, config);
                voucher.addLine(JournalVoucherLine.ofDebit(
                        lineNo++, expense, bounceCharges,
                        SubledgerType.NONE, null, null,
                        "Bank cheque return charges #" + pdc.getChequeNumber(), pdc.getChequeNumber()));
                JournalVoucherLine bankChargeCredit = JournalVoucherLine.ofCredit(
                        lineNo++, bank, bounceCharges,
                        SubledgerType.NONE, null, null,
                        "Bank cheque return fee #" + pdc.getChequeNumber(), pdc.getChequeNumber());
                bankChargeCredit.assignBankReference(pdc.getChequeNumber());
                voucher.addLine(bankChargeCredit);
            }
        }

        voucher.post(actor != null ? actor : "pdc-system");
        return voucherRepository.save(voucher);
    }

    private void publishSyncIfLinked(
            PdcCheque pdc,
            String targetStatus,
            LocalDate actionDate,
            String reason,
            String actor
    ) {
        if (eventPublisher == null || pdc.getSourceType() == PdcSourceType.STANDALONE || pdc.getSourceId() == null) {
            return;
        }
        eventPublisher.publishEvent(new PdcStatusSyncEvent(
                pdc.getTenantId(),
                pdc.getCompanyId(),
                pdc.getSourceType().name(),
                pdc.getSourceId(),
                targetStatus,
                actionDate,
                reason,
                actor
        ));
    }

    private PdcAccounts ensurePdcAccounts(Long tenantId, Long companyId, CompanyFinanceConfig config) {
        Account pdcRec = config.getDefaultPdcReceivableAccount();
        Account pdcPay = config.getDefaultPdcPayableAccount();
        boolean dirty = false;

        if (pdcRec == null) {
            pdcRec = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1025")
                    .orElseGet(() -> createFallbackAccount(
                            tenantId, companyId, "1100", AccountRootType.ASSET,
                            "1025", "Cheques in Hand / PDC Receivable", "पछिको मितिको चेक (प्राप्त)",
                            AccountClassification.OTHER_CURRENT_ASSET
                    ));
            config.setDefaultPdcReceivableAccount(pdcRec);
            dirty = true;
        }

        if (pdcPay == null) {
            pdcPay = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "2015")
                    .orElseGet(() -> createFallbackAccount(
                            tenantId, companyId, "2100", AccountRootType.LIABILITY,
                            "2015", "PDC Payable / Post-Dated Cheques Issued", "पछिको मितिको चेक (भुक्तानी)",
                            AccountClassification.OTHER_CURRENT_LIABILITY
                    ));
            config.setDefaultPdcPayableAccount(pdcPay);
            dirty = true;
        }

        if (dirty) {
            configRepository.save(config);
        }
        return new PdcAccounts(pdcRec, pdcPay);
    }

    private Account createFallbackAccount(
            Long tenantId,
            Long companyId,
            String preferredGroupCode,
            AccountRootType rootType,
            String code,
            String name,
            String nameNepali,
            AccountClassification classification
    ) {
        AccountGroup group = accountGroupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, preferredGroupCode)
                .orElseGet(() -> accountGroupRepository
                        .findByTenantIdAndCompanyIdAndRootTypeOrderByDisplayOrderAscCodeAsc(tenantId, companyId, rootType)
                        .stream().findFirst()
                        .orElseThrow(() -> new ValidationException("Chart of Accounts group missing for " + rootType)));
        return accountRepository.save(Account.create(
                tenantId, companyId, group, code, name, nameNepali, classification, false, true, "NPR", true
        ));
    }

    private Account resolveCustomerAdvanceAccount(Long tenantId, Long companyId,
                                                  CompanyFinanceConfig config, Account fallback) {
        if (config.getDefaultCustomerAdvanceAccount() != null) {
            return config.getDefaultCustomerAdvanceAccount();
        }
        return accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                tenantId, companyId, AccountClassification.CUSTOMER_ADVANCE).orElse(fallback);
    }

    private Account resolveBankChargeExpenseAccount(Long tenantId, Long companyId, CompanyFinanceConfig config) {
        return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6090")
                .or(() -> accountRepository.findFirstByTenantIdAndCompanyIdAndClassificationAndIsActiveTrue(
                        tenantId, companyId, AccountClassification.OPERATING_EXPENSE))
                .or(() -> accountRepository.findByTenantIdAndCompanyIdAndRootTypeOrderByCodeAsc(
                        tenantId, companyId, AccountRootType.EXPENSE).stream().findFirst())
                .orElseGet(config::getDefaultPayableAccount);
    }

    private CompanyFinanceConfig getOrCreateConfig(Long tenantId, Long companyId) {
        return configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .orElseGet(() -> {
                    coaService.seedStandardNepalCoa(tenantId, companyId, "system");
                    return configRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                            .orElseGet(() -> configRepository.save(CompanyFinanceConfig.createDefault(tenantId, companyId)));
                });
    }

    private Account resolveBankAccount(Long tenantId, Long companyId, Long preferredId, Long fallbackId) {
        Long id = preferredId != null ? preferredId : fallbackId;
        if (id == null) {
            return null;
        }
        Account account = accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Bank account " + id + " not found"));
        if (!Boolean.TRUE.equals(account.getIsBankOrCash())) {
            throw new ValidationException("Account '" + account.getName() + "' must be a Bank or Cash account");
        }
        return account;
    }

    private Long parseBankAccountId(Long tenantId, Long companyId, String bankAccountIdOrCode) {
        if (bankAccountIdOrCode == null || bankAccountIdOrCode.isBlank()) {
            return null;
        }
        String raw = bankAccountIdOrCode.trim();
        try {
            long id = Long.parseLong(raw);
            return accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                    .map(Account::getId)
                    .orElse(null);
        } catch (NumberFormatException ignored) {
            return accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, raw)
                    .map(Account::getId)
                    .orElse(null);
        }
    }

    private PdcCheque lockPdc(Long tenantId, Long companyId, Long pdcId) {
        return pdcRepository.findByIdForUpdate(tenantId, companyId, pdcId)
                .orElseThrow(() -> new ResourceNotFoundException("PDC entry " + pdcId + " not found"));
    }

    private Long resolveReadBranch(Long requestedBranchId, boolean includeAllBranches) {
        if (branchScopeGuard != null) {
            return branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(requestedBranchId, includeAllBranches);
        }
        return includeAllBranches ? null
                : (requestedBranchId != null ? requestedBranchId : BranchReadScope.resolveReadBranchId());
    }

    private Long resolveWritableBranch(Long requestedBranchId) {
        if (branchScopeGuard != null) {
            if (requestedBranchId != null) {
                branchScopeGuard.assertBranchAccess(requestedBranchId);
                return requestedBranchId;
            }
            return branchScopeGuard.requireWritableBranch();
        }
        return requestedBranchId != null ? requestedBranchId : BranchReadScope.resolveReadBranchId();
    }

    private void assertPdcBranchAccess(PdcCheque pdc) {
        if (branchScopeGuard != null && pdc.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(pdc.getBranchId());
        }
    }

    private Long resolveWritableFiscalYearId(Long tenantId, Long companyId, LocalDate date) {
        return resolveWritableFiscalYearId(tenantId, companyId, date, null);
    }

    private Long resolveWritableFiscalYearId(Long tenantId, Long companyId, LocalDate date, Long candidateFyId) {
        if (candidateFyId != null && candidateFyId > 0) {
            if (businessContextAccessor != null) {
                businessContextAccessor.assertFiscalYearWritable(candidateFyId, date);
            }
            return candidateFyId;
        }
        if (businessContextAccessor != null) {
            Long active = businessContextAccessor.findFiscalYearId();
            if (active != null && active > 0) {
                businessContextAccessor.assertFiscalYearWritable(active, date);
                return active;
            }
        }
        return resolveFiscalYearId(tenantId, companyId, null, date);
    }

    private void assertFiscalYearWritable(Long tenantId, Long companyId, Long fiscalYearId, LocalDate date) {
        if (businessContextAccessor == null) {
            return;
        }
        Long targetFy = fiscalYearId != null && fiscalYearId > 0
                ? fiscalYearId
                : businessContextAccessor.findFiscalYearId();
        if (targetFy != null && targetFy > 0) {
            businessContextAccessor.assertFiscalYearWritable(targetFy, date);
        }
    }

    private Long resolveFiscalYearId(Long tenantId, Long companyId, Long existingFyId, LocalDate date) {
        if (existingFyId != null && existingFyId > 0) {
            return existingFyId;
        }
        if (fiscalYearRepository != null) {
            List<CompanyFiscalYear> years = fiscalYearRepository
                    .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            return years.stream()
                    .filter(fy -> fy.getStartDateAd() != null && fy.getEndDateAd() != null
                            && !date.isBefore(fy.getStartDateAd())
                            && !date.isAfter(fy.getEndDateAd()))
                    .map(CompanyFiscalYear::getId)
                    .findFirst()
                    .or(() -> years.stream()
                            .filter(CompanyFiscalYear::isActive)
                            .map(CompanyFiscalYear::getId)
                            .findFirst())
                    .or(() -> years.stream().map(CompanyFiscalYear::getId).findFirst())
                    .orElse(null);
        }
        return null;
    }

    private String resolveFiscalPeriodKey(Long tenantId, Long companyId, Long fiscalYearId, LocalDate date) {
        if (fiscalYearId != null && fiscalYearRepository != null) {
            Optional<CompanyFiscalYear> fyOpt = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(
                    tenantId, companyId, fiscalYearId);
            if (fyOpt.isPresent()) {
                return fyOpt.get().getCode().replace("/", "-");
            }
        }
        try {
            NepaliDate nd = NepaliDateConverter.fromAd(date);
            int bsYear = nd.year();
            int startYear = nd.month() >= 4 ? bsYear : bsYear - 1;
            int endShort = (startYear + 1) % 100;
            return startYear + "-" + String.format("%02d", endShort);
        } catch (Exception ex) {
            throw FiscalYearOperationException.outOfRange(String.valueOf(date));
        }
    }

    private SubledgerType toSubledgerType(PdcPartyType partyType) {
        if (partyType == PdcPartyType.CUSTOMER) return SubledgerType.CUSTOMER;
        if (partyType == PdcPartyType.SUPPLIER) return SubledgerType.SUPPLIER;
        return SubledgerType.NONE;
    }

    private boolean matchesDueFilter(PdcCheque pdc, String dueFilter, LocalDate today, LocalDate upcomingLimit) {
        boolean isOpen = pdc.getStatus() == PdcStatus.PENDING || pdc.getStatus() == PdcStatus.DEPOSITED;
        return switch (dueFilter) {
            case "DUE_TODAY" -> isOpen && pdc.getChequeDate().isEqual(today);
            case "OVERDUE" -> isOpen && pdc.getChequeDate().isBefore(today);
            case "UPCOMING_7D" -> isOpen && !pdc.getChequeDate().isBefore(today) && !pdc.getChequeDate().isAfter(upcomingLimit);
            default -> true;
        };
    }

    private boolean matchesSearch(PdcCheque pdc, String query) {
        return containsIgnoreCase(pdc.getChequeNumber(), query)
                || containsIgnoreCase(pdc.getPartyName(), query)
                || containsIgnoreCase(pdc.getDrawerBankName(), query);
    }

    private boolean containsIgnoreCase(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private Map<Long, Account> loadAccountMap(Long tenantId, Long companyId, List<PdcCheque> rows) {
        Map<Long, Account> map = new HashMap<>();
        for (PdcCheque p : rows) {
            if (p.getDepositAccountId() != null && !map.containsKey(p.getDepositAccountId())) {
                accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, p.getDepositAccountId())
                        .ifPresent(acc -> map.put(acc.getId(), acc));
            }
        }
        return map;
    }

    private Map<Long, String> loadVoucherNumberMap(Long tenantId, Long companyId, List<PdcCheque> rows) {
        Map<Long, String> map = new HashMap<>();
        for (PdcCheque p : rows) {
            loadVoucherNumber(tenantId, companyId, p.getPdcVoucherId(), map);
            loadVoucherNumber(tenantId, companyId, p.getClearingVoucherId(), map);
            loadVoucherNumber(tenantId, companyId, p.getBounceVoucherId(), map);
        }
        return map;
    }

    private void loadVoucherNumber(Long tenantId, Long companyId, Long voucherId, Map<Long, String> map) {
        if (voucherId != null && !map.containsKey(voucherId)) {
            voucherRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, voucherId)
                    .ifPresent(v -> map.put(voucherId, v.getVoucherNumber()));
        }
    }

    private PdcChequeResponse toSingleResponse(PdcCheque pdc) {
        List<PdcCheque> single = List.of(pdc);
        LocalDate today = LocalDate.now(KTM_ZONE);
        return toResponse(
                pdc,
                today,
                loadAccountMap(pdc.getTenantId(), pdc.getCompanyId(), single),
                loadVoucherNumberMap(pdc.getTenantId(), pdc.getCompanyId(), single)
        );
    }

    private PdcChequeResponse toResponse(
            PdcCheque p,
            LocalDate today,
            Map<Long, Account> accountCache,
            Map<Long, String> voucherNumbers
    ) {
        Account bank = p.getDepositAccountId() != null ? accountCache.get(p.getDepositAccountId()) : null;
        String chequeDateNp = NepaliDateConverter.isConvertible(p.getChequeDate())
                ? NepaliDateConverter.format(p.getChequeDate())
                : p.getChequeDate().toString();

        String dueAlertStatus = "SETTLED";
        if (p.getStatus() == PdcStatus.PENDING || p.getStatus() == PdcStatus.DEPOSITED) {
            if (p.getChequeDate().isBefore(today)) {
                dueAlertStatus = "OVERDUE";
            } else if (p.getChequeDate().isEqual(today)) {
                dueAlertStatus = "DUE_TODAY";
            } else if (!p.getChequeDate().isAfter(today.plusDays(7))) {
                dueAlertStatus = "UPCOMING_7D";
            } else {
                dueAlertStatus = "FUTURE";
            }
        }

        return new PdcChequeResponse(
                p.getId(),
                p.getBranchId(),
                p.getFiscalYearId(),
                p.getDirection(),
                p.getSourceType(),
                p.getSourceId(),
                p.getChequeNumber(),
                p.getChequeDate(),
                chequeDateNp,
                p.getDrawerBankName(),
                p.getBankBranch(),
                p.getPartyType(),
                p.getPartyId(),
                p.getPartyName(),
                p.getDepositAccountId(),
                bank != null ? bank.getCode() : null,
                bank != null ? bank.getName() : null,
                p.getAmount(),
                p.getBounceCharges(),
                p.getStatus(),
                dueAlertStatus,
                p.getDepositedAt(),
                p.getClearedAt(),
                p.getBouncedAt(),
                p.getBounceReason(),
                p.getRemarks(),
                p.getPdcVoucherId(),
                p.getPdcVoucherId() != null ? voucherNumbers.get(p.getPdcVoucherId()) : null,
                p.getClearingVoucherId(),
                p.getClearingVoucherId() != null ? voucherNumbers.get(p.getClearingVoucherId()) : null,
                p.getBounceVoucherId(),
                p.getBounceVoucherId() != null ? voucherNumbers.get(p.getBounceVoucherId()) : null,
                p.getChequePrintedAt(),
                p.getChequePrintedCount(),
                p.getPayeeName(),
                p.getAcPayeeOnly(),
                p.getCreatedAt(),
                p.getCreatedBy(),
                p.getVersion() != null ? p.getVersion().longValue() : null
        );
    }

    private BigDecimal safeMoney(BigDecimal val) {
        return val != null ? val.setScale(2, RoundingMode.HALF_UP) : ZERO;
    }

    private record PdcAccounts(Account pdcReceivable, Account pdcPayable) {
    }
}
