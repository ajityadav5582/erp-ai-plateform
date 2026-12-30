package com.erp.business.finance.application.loan;

import com.erp.business.finance.application.loan.dto.BookYearEndInterestRequest;
import com.erp.business.finance.application.loan.dto.ChangeLoanRateRequest;
import com.erp.business.finance.application.loan.dto.CreateLoanRequest;
import com.erp.business.finance.application.loan.dto.LoanDetailResponse;
import com.erp.business.finance.application.loan.dto.LoanKpiSummary;
import com.erp.business.finance.application.loan.dto.LoanListResponse;
import com.erp.business.finance.application.loan.dto.LoanPaymentResponse;
import com.erp.business.finance.application.loan.dto.LoanRateHistoryResponse;
import com.erp.business.finance.application.loan.dto.LoanResponse;
import com.erp.business.finance.application.loan.dto.LoanStatementLineResponse;
import com.erp.business.finance.application.loan.dto.LoanStatementResponse;
import com.erp.business.finance.application.loan.dto.LoansReportRowResponse;
import com.erp.business.finance.application.loan.dto.LoansSummaryReportResponse;
import com.erp.business.finance.application.loan.dto.RecordLoanPaymentRequest;
import com.erp.business.finance.application.loan.dto.UpdateLoanRequest;
import com.erp.business.finance.application.loan.dto.YearEndInterestItemResponse;
import com.erp.business.finance.application.loan.dto.YearEndInterestPreviewResponse;
import com.erp.business.finance.domain.loan.DisbursementMode;
import com.erp.business.finance.domain.loan.Loan;
import com.erp.business.finance.domain.loan.LoanAmortizationEngine;
import com.erp.business.finance.domain.loan.LoanPayment;
import com.erp.business.finance.domain.loan.LoanPaymentStatus;
import com.erp.business.finance.domain.loan.LoanPaymentType;
import com.erp.business.finance.domain.loan.LoanRateHistory;
import com.erp.business.finance.domain.loan.LoanScheduleLine;
import com.erp.business.finance.domain.loan.LoanScheduleParams;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;
import com.erp.business.finance.domain.loan.LoanYearEndAccrual;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import com.erp.platform.security.annotation.RequiresPermission;
import com.erp.platform.shared.finance.LoanPurchaseBillPort;
import com.erp.platform.shared.numbering.DocumentNumberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class LoanServiceImpl implements LoanService {

    private static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");
    private static final BigDecimal DEFAULT_NON_BANK_TDS_RATE = new BigDecimal("15.00");
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal ZERO_RATE = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWELVE_HUNDRED = new BigDecimal("1200");

    private final LoanRepository loanRepository;
    private final LoanRateHistoryRepository rateHistoryRepository;
    private final LoanPaymentRepository paymentRepository;
    private final CompanyRepository companyRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final DocumentNumberService documentNumberService;

    private BranchScopeGuard branchScopeGuard;
    private LoanVoucherPort loanVoucherPort;
    private LoanPurchaseBillPort loanPurchaseBillPort;
    private LoanYearEndAccrualRepository yearEndAccrualRepository;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Autowired(required = false)
    public void setLoanVoucherPort(LoanVoucherPort loanVoucherPort) {
        this.loanVoucherPort = loanVoucherPort;
    }

    @Autowired(required = false)
    public void setLoanPurchaseBillPort(LoanPurchaseBillPort loanPurchaseBillPort) {
        this.loanPurchaseBillPort = loanPurchaseBillPort;
    }

    @Autowired(required = false)
    public void setYearEndAccrualRepository(LoanYearEndAccrualRepository yearEndAccrualRepository) {
        this.yearEndAccrualRepository = yearEndAccrualRepository;
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CREATE)
    public LoanResponse createLoan(Long tenantId, Long companyId, CreateLoanRequest request, String actor) {
        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(request.branchId())
                : request.branchId();

        LocalDate disbursementDate = request.disbursementDate();
        if (request.disbursementMode() == DisbursementMode.BANK_CASH) {
            validateBooksLockDate(tenantId, companyId, disbursementDate,
                    "Cannot create BANK_CASH loan on or before company books lock date");
        }

        Long fiscalYearId = resolveFiscalYearId(tenantId, companyId, disbursementDate, request.fiscalYearId());

        int tenureMonths = request.tenureMonths() != null ? request.tenureMonths() : 0;
        if ((request.loanType() == LoanType.TERM_EMI || request.loanType() == LoanType.HIRE_PURCHASE)
                && tenureMonths <= 0) {
            throw new ValidationException("Tenure months must be positive for " + request.loanType());
        }

        int openingPaid = request.instalmentsPaidOpening() != null ? request.instalmentsPaidOpening() : 0;
        if (tenureMonths > 0 && openingPaid > tenureMonths) {
            throw new ValidationException("Opening paid instalments cannot exceed total tenure months");
        }

        BigDecimal principal = request.principalAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal outstanding = request.outstandingPrincipal() != null
                ? request.outstandingPrincipal().setScale(2, RoundingMode.HALF_UP)
                : principal;
        if (outstanding.compareTo(principal) > 0 && request.loanType() != LoanType.OVERDRAFT) {
            throw new ValidationException("Outstanding principal cannot exceed original principal amount");
        }

        BigDecimal baseRate = request.baseRate() != null ? request.baseRate().setScale(4, RoundingMode.HALF_UP) : ZERO_RATE;
        BigDecimal premiumRate = request.premiumRate() != null ? request.premiumRate().setScale(4, RoundingMode.HALF_UP) : ZERO_RATE;
        BigDecimal annualRate = resolveAnnualRate(baseRate, premiumRate, request.annualInterestRate());

        boolean withholdTds = request.withholdTdsOnInterest() != null
                ? request.withholdTdsOnInterest()
                : request.lenderType().isTdsWithholdingDefault();

        BigDecimal tdsRate;
        if (request.tdsRate() != null) {
            tdsRate = request.tdsRate().setScale(2, RoundingMode.HALF_UP);
        } else if (withholdTds) {
            tdsRate = DEFAULT_NON_BANK_TDS_RATE;
        } else {
            tdsRate = ZERO_MONEY;
        }

        BigDecimal emiAmount = resolveEmiAmount(
                request.loanType(),
                principal,
                annualRate,
                tenureMonths,
                request.emiAmount()
        );

        LocalDate firstDueDate = request.firstDueDate();
        if (firstDueDate == null && request.loanType() != LoanType.OVERDRAFT) {
            firstDueDate = disbursementDate.plusMonths(1);
        }

        String loanNumber = resolveLoanNumber(tenantId, companyId, branchId, disbursementDate, fiscalYearId, request.loanNumber());

        Loan loan = Loan.create(
                tenantId,
                companyId,
                branchId,
                fiscalYearId,
                loanNumber,
                request.lenderType(),
                request.lenderName(),
                request.lenderPan(),
                request.loanType(),
                request.disbursementMode(),
                request.ledgerAccountId(),
                request.linkedPurchaseBillId(),
                principal,
                outstanding,
                request.sanctionedLimit(),
                request.processingFee(),
                baseRate,
                premiumRate,
                annualRate,
                tenureMonths,
                openingPaid,
                disbursementDate,
                firstDueDate,
                emiAmount,
                withholdTds,
                tdsRate,
                request.currencyCode(),
                request.notes(),
                actor
        );

        Loan saved = loanRepository.save(loan);

        LoanRateHistory initialRate = LoanRateHistory.create(
                tenantId,
                companyId,
                branchId,
                fiscalYearId,
                saved.getId(),
                disbursementDate,
                baseRate,
                premiumRate,
                annualRate,
                emiAmount,
                "Initial loan rate at disbursement",
                actor
        );
        rateHistoryRepository.save(initialRate);

        if (saved.getDisbursementMode() == DisbursementMode.STRAIGHT_TO_SUPPLIER
                && saved.getLinkedPurchaseBillId() != null
                && loanPurchaseBillPort != null) {
            loanPurchaseBillPort.settlePurchaseBillByLoan(
                    tenantId, companyId, saved.getLinkedPurchaseBillId(), principal, saved.getLoanNumber());
        }

        if (loanVoucherPort != null && (saved.getDisbursementMode() == DisbursementMode.BANK_CASH
                || saved.getDisbursementMode() == DisbursementMode.OPENING_BALANCE)) {
            Optional<Long> linkedAccountId = loanVoucherPort.postDisbursementVoucher(saved, request.bankAccountId(), actor);
            if (linkedAccountId.isPresent() && saved.getLedgerAccountId() == null) {
                saved.setLedgerAccountId(linkedAccountId.get());
                saved = loanRepository.save(saved);
            }
        }

        LocalDate today = LocalDate.now(NEPAL_ZONE);
        return toLoanResponse(saved, 0, today);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public LoanResponse updateLoan(Long tenantId, Long companyId, Long loanId, UpdateLoanRequest request, String actor) {
        Loan loan = loadAuthorizedLoan(tenantId, companyId, loanId);
        if (loan.getStatus() == LoanStatus.CLOSED) {
            throw new ConflictException("Cannot edit closed loan " + loan.getLoanNumber());
        }
        if (request.lenderName() != null && request.lenderName().isBlank()) {
            throw new ValidationException("Lender name cannot be blank");
        }

        boolean currentWithholdTds = Boolean.TRUE.equals(loan.getWithholdTdsOnInterest());
        BigDecimal currentTdsRate = loan.getTdsRate() != null
                ? loan.getTdsRate().setScale(2, RoundingMode.HALF_UP)
                : ZERO_MONEY;
        BigDecimal requestedTdsRate = request.tdsRate() != null
                ? request.tdsRate().setScale(2, RoundingMode.HALF_UP)
                : null;

        boolean firstDueDateChanged = request.firstDueDate() != null
                && !request.firstDueDate().equals(loan.getFirstDueDate());
        boolean tenureChanged = request.tenureMonths() != null
                && !request.tenureMonths().equals(loan.getTenureMonths());
        boolean withholdTdsChanged = request.withholdTdsOnInterest() != null
                && !request.withholdTdsOnInterest().equals(currentWithholdTds);
        boolean tdsRateChanged = requestedTdsRate != null
                && requestedTdsRate.compareTo(currentTdsRate) != 0;

        if (firstDueDateChanged || tenureChanged || withholdTdsChanged || tdsRateChanged) {
            boolean hasPostedPayments = paymentRepository != null
                    && paymentRepository.existsByTenantIdAndCompanyIdAndLoanIdAndStatus(
                            tenantId, companyId, loanId, LoanPaymentStatus.POSTED);
            boolean hasYearEndAccruals = yearEndAccrualRepository != null
                    && yearEndAccrualRepository.existsByTenantIdAndCompanyIdAndLoanId(
                            tenantId, companyId, loanId);
            if (hasPostedPayments || hasYearEndAccruals) {
                throw new ConflictException(
                        "Cannot modify financial terms after payments or year-end accruals have been posted. "
                                + "Cancel posted payments first or use Change Rate.");
            }

            int nextTenureMonths = request.tenureMonths() != null
                    ? request.tenureMonths()
                    : (loan.getTenureMonths() != null ? loan.getTenureMonths() : 0);
            if ((loan.getLoanType() == LoanType.TERM_EMI || loan.getLoanType() == LoanType.HIRE_PURCHASE)
                    && nextTenureMonths <= 0) {
                throw new ValidationException("Tenure months must be positive for " + loan.getLoanType());
            }
            int openingPaid = loan.getInstalmentsPaidOpening() != null ? loan.getInstalmentsPaidOpening() : 0;
            if (nextTenureMonths > 0 && openingPaid > nextTenureMonths) {
                throw new ValidationException("Opening paid instalments cannot exceed total tenure months");
            }

            boolean nextWithholdTds = request.withholdTdsOnInterest() != null
                    ? request.withholdTdsOnInterest()
                    : currentWithholdTds;
            BigDecimal nextTdsRate = nextWithholdTds
                    ? (requestedTdsRate != null
                            ? requestedTdsRate
                            : (currentTdsRate.signum() > 0 ? currentTdsRate : DEFAULT_NON_BANK_TDS_RATE))
                    : ZERO_MONEY;
            LocalDate nextFirstDueDate = request.firstDueDate() != null
                    ? request.firstDueDate()
                    : loan.getFirstDueDate();

            int remainingTenure = Math.max(0, nextTenureMonths - openingPaid);
            BigDecimal recalculatedEmi = resolveEmiAmount(
                    loan.getLoanType(),
                    safeMoney(loan.getOutstandingPrincipal()),
                    loan.getAnnualInterestRate(),
                    remainingTenure,
                    null
            );

            loan.updateFinancialTerms(
                    nextFirstDueDate,
                    nextTenureMonths,
                    nextWithholdTds,
                    nextTdsRate,
                    recalculatedEmi
            );
        }

        loan.updateMetadata(
                request.lenderName(),
                request.lenderPan(),
                request.sanctionedLimit(),
                request.notes(),
                actor
        );

        Loan saved = loanRepository.save(loan);
        int postedInstalments = countPostedInstalments(tenantId, companyId, saved.getId());
        return toLoanResponse(saved, postedInstalments, LocalDate.now(NEPAL_ZONE));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public LoanListResponse listLoans(Long tenantId, Long companyId, Long branchId, LoanStatus status, LoanType loanType) {
        List<Loan> allScopedLoans = loadScopedLoans(tenantId, companyId, branchId);
        LocalDate today = LocalDate.now(NEPAL_ZONE);

        List<LoanResponse> allResponses = allScopedLoans.stream()
                .map(loan -> {
                    int postedInstalments = countPostedInstalments(tenantId, companyId, loan.getId());
                    return toLoanResponse(loan, postedInstalments, today);
                })
                .toList();

        LoanKpiSummary summary = buildSummary(allResponses);

        List<LoanResponse> filtered = allResponses.stream()
                .filter(l -> status == null || l.status() == status)
                .filter(l -> loanType == null || l.loanType() == loanType)
                .toList();

        return new LoanListResponse(summary, filtered);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public LoanDetailResponse getLoanDetail(Long tenantId, Long companyId, Long id) {
        Loan loan = loadAuthorizedLoan(tenantId, companyId, id);
        return buildLoanDetailResponse(loan);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_POST)
    public LoanPaymentResponse recordPayment(Long tenantId, Long companyId, Long loanId,
                                             RecordLoanPaymentRequest request, String actor) {
        Loan loan = loadAuthorizedLoan(tenantId, companyId, loanId);
        if (loan.getStatus() != LoanStatus.ACTIVE) {
            throw new ConflictException("Cannot record payment on closed loan " + loan.getLoanNumber());
        }

        LocalDate paymentDate = request.paymentDate();
        validateBooksLockDate(tenantId, companyId, paymentDate,
                "Cannot record loan payment on or before company books lock date");

        BigDecimal principal = safeMoney(request.principalAmount());
        BigDecimal interest = safeMoney(request.interestAmount());
        BigDecimal penal = safeMoney(request.penalCharges());

        if (request.paymentType() == LoanPaymentType.INTEREST_ADDED) {
            if (interest.signum() <= 0) {
                throw new ValidationException("Interest amount must be positive for INTEREST_ADDED");
            }
            if (principal.signum() > 0) {
                throw new ValidationException("Principal amount must be 0.00 for INTEREST_ADDED");
            }
        } else {
            if (principal.add(interest).add(penal).signum() <= 0) {
                throw new ValidationException("At least one payment component (principal, interest, or penal charges) must be positive");
            }
            if (principal.compareTo(safeMoney(loan.getOutstandingPrincipal())) > 0) {
                throw new ValidationException(
                        "Principal payment (" + principal + ") exceeds outstanding principal ("
                                + loan.getOutstandingPrincipal() + ")");
            }
        }

        BigDecimal tdsAmount = ZERO_MONEY;
        if (Boolean.TRUE.equals(loan.getWithholdTdsOnInterest())
                && interest.signum() > 0
                && loan.getTdsRate() != null
                && loan.getTdsRate().signum() > 0) {
            tdsAmount = interest.multiply(loan.getTdsRate())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        }

        BigDecimal netAmountPaid;
        BigDecimal capitalizedAmount = interest;
        if (request.paymentType() == LoanPaymentType.INTEREST_ADDED) {
            netAmountPaid = ZERO_MONEY;
            capitalizedAmount = interest.subtract(tdsAmount).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
        } else {
            netAmountPaid = principal.add(interest).add(penal).subtract(tdsAmount).setScale(2, RoundingMode.HALF_UP);
            if (netAmountPaid.signum() < 0) {
                throw new ValidationException("TDS amount cannot exceed total payment");
            }
        }

        Long resolvedFy = resolveFiscalYearId(tenantId, companyId, paymentDate, null);
        Long fiscalYearId = resolvedFy != null ? resolvedFy : loan.getFiscalYearId();
        String paymentNumber = resolvePaymentNumber(tenantId, companyId);

        LoanPayment payment = LoanPayment.create(
                tenantId,
                companyId,
                loan.getBranchId(),
                fiscalYearId,
                loan.getId(),
                paymentNumber,
                request.paymentType(),
                paymentDate,
                principal,
                interest,
                penal,
                tdsAmount,
                netAmountPaid,
                request.bankAccountId(),
                request.bankReference(),
                null,
                actor
        );

        loan.applyPayment(request.paymentType(), principal, capitalizedAmount);
        loanRepository.save(loan);

        LoanPayment savedPayment = paymentRepository.save(payment);

        if (loanVoucherPort != null) {
            Optional<Long> voucherId = loanVoucherPort.postPaymentVoucher(loan, savedPayment, actor);
            if (voucherId.isPresent()) {
                savedPayment.setVoucherId(voucherId.get());
                savedPayment = paymentRepository.save(savedPayment);
            }
        }

        return toPaymentResponse(savedPayment);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_CANCEL)
    public LoanPaymentResponse cancelPayment(Long tenantId, Long companyId, Long loanId, Long paymentId,
                                             String reason, String actor) {
        Loan loan = loadAuthorizedLoan(tenantId, companyId, loanId);
        LoanPayment payment = paymentRepository.findByTenantIdAndCompanyIdAndLoanIdAndId(
                        tenantId, companyId, loanId, paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan payment not found: " + paymentId));

        if (payment.getStatus() == LoanPaymentStatus.CANCELLED) {
            throw new ConflictException("Loan payment " + payment.getPaymentNumber() + " is already cancelled");
        }
        if (Boolean.TRUE.equals(payment.getTdsDeposited())) {
            throw new ConflictException(
                    "Cannot cancel loan payment " + payment.getPaymentNumber() + " because TDS has already been deposited");
        }

        validateBooksLockDate(tenantId, companyId, payment.getPaymentDate(),
                "Cannot cancel loan payment on or before company books lock date");

        payment.cancel();
        BigDecimal capitalizedToReverse = payment.getPaymentType() == LoanPaymentType.INTEREST_ADDED
                ? safeMoney(payment.getInterestAmount()).subtract(safeMoney(payment.getTdsAmount())).max(ZERO_MONEY)
                : ZERO_MONEY;
        loan.reversePaymentEffect(payment.getPaymentType(), payment.getPrincipalAmount(), capitalizedToReverse);

        loanRepository.save(loan);
        LoanPayment savedPayment = paymentRepository.save(payment);

        if (loanVoucherPort != null) {
            loanVoucherPort.postPaymentReversalVoucher(loan, savedPayment, reason, actor);
        }

        return toPaymentResponse(savedPayment);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public LoanDetailResponse changeRate(Long tenantId, Long companyId, Long loanId,
                                         ChangeLoanRateRequest request, String actor) {
        Loan loan = loadAuthorizedLoan(tenantId, companyId, loanId);
        if (loan.getStatus() != LoanStatus.ACTIVE) {
            throw new ConflictException("Cannot change interest rate on closed loan " + loan.getLoanNumber());
        }

        BigDecimal baseRate = request.baseRate() != null
                ? request.baseRate().setScale(4, RoundingMode.HALF_UP)
                : ZERO_RATE;
        BigDecimal premiumRate = request.premiumRate() != null
                ? request.premiumRate().setScale(4, RoundingMode.HALF_UP)
                : ZERO_RATE;
        BigDecimal annualRate = resolveAnnualRate(baseRate, premiumRate, request.annualInterestRate());

        int postedInstalments = countPostedInstalments(tenantId, companyId, loan.getId());
        int totalPaid = (loan.getInstalmentsPaidOpening() != null ? loan.getInstalmentsPaidOpening() : 0) + postedInstalments;
        int remainingTenure = Math.max(0, (loan.getTenureMonths() != null ? loan.getTenureMonths() : 0) - totalPaid);

        BigDecimal newEmi = resolveEmiAmount(
                loan.getLoanType(),
                safeMoney(loan.getOutstandingPrincipal()),
                annualRate,
                remainingTenure,
                null
        );

        loan.updateInterestRate(baseRate, premiumRate, annualRate, newEmi);
        loanRepository.save(loan);

        LoanRateHistory historyEntry = LoanRateHistory.create(
                tenantId,
                companyId,
                loan.getBranchId(),
                loan.getFiscalYearId(),
                loan.getId(),
                request.effectiveDate(),
                baseRate,
                premiumRate,
                annualRate,
                newEmi,
                request.reason(),
                actor
        );
        rateHistoryRepository.save(historyEntry);

        return buildLoanDetailResponse(loan);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public LoanResponse closeLoan(Long tenantId, Long companyId, Long loanId, String actor) {
        Loan loan = loadAuthorizedLoan(tenantId, companyId, loanId);
        if (loan.getStatus() == LoanStatus.CLOSED) {
            int posted = countPostedInstalments(tenantId, companyId, loan.getId());
            return toLoanResponse(loan, posted, LocalDate.now(NEPAL_ZONE));
        }
        if (safeMoney(loan.getOutstandingPrincipal()).compareTo(ZERO_MONEY) > 0) {
            throw new ConflictException(
                    "Cannot close loan " + loan.getLoanNumber()
                            + " while outstanding principal is " + loan.getOutstandingPrincipal());
        }
        loan.close();
        Loan saved = loanRepository.save(loan);
        int posted = countPostedInstalments(tenantId, companyId, saved.getId());
        return toLoanResponse(saved, posted, LocalDate.now(NEPAL_ZONE));
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public YearEndInterestPreviewResponse getYearEndInterestPreview(Long tenantId, Long companyId,
                                                                    Long branchId, Long fiscalYearId) {
        CompanyFiscalYear fy = resolveTargetFiscalYear(tenantId, companyId, fiscalYearId);
        LocalDate periodEnd = fy.getEndDateAd();
        LocalDate reversalDate = periodEnd.plusDays(1);

        List<Loan> scopedLoans = loadScopedLoans(tenantId, companyId, branchId);
        Map<Long, LoanYearEndAccrual> existingByLoan = loadExistingAccrualsByLoan(tenantId, companyId, fy.getId());

        List<YearEndInterestItemResponse> items = new ArrayList<>();
        BigDecimal totalAccrued = ZERO_MONEY;
        int pendingCount = 0;
        int bookedCount = 0;

        for (Loan loan : scopedLoans) {
            if (loan.getStatus() != LoanStatus.ACTIVE) {
                continue;
            }
            if (safeMoney(loan.getOutstandingPrincipal()).signum() <= 0) {
                continue;
            }
            if (loan.getDisbursementDate() != null && loan.getDisbursementDate().isAfter(periodEnd)) {
                continue;
            }

            LoanYearEndAccrual existing = existingByLoan.get(loan.getId());
            if (existing != null) {
                bookedCount++;
                totalAccrued = totalAccrued.add(existing.getAccruedAmount());
                items.add(new YearEndInterestItemResponse(
                        loan.getId(),
                        loan.getLoanNumber(),
                        loan.getLenderName(),
                        loan.getLoanType(),
                        existing.getPrincipalBase(),
                        existing.getAnnualInterestRate(),
                        existing.getFromDate(),
                        existing.getToDate(),
                        existing.getDaysAccrued(),
                        existing.getAccruedAmount(),
                        true,
                        existing.getAccrualVoucherId(),
                        existing.getReversalVoucherId(),
                        existing.getReversalDate()
                ));
            } else {
                LocalDate fromDate = resolveAccrualStartDate(tenantId, companyId, loan, periodEnd);
                long days = fromDate != null ? Math.max(0L, ChronoUnit.DAYS.between(fromDate, periodEnd)) : 0L;
                BigDecimal accrued = LoanAmortizationEngine.calculateDayCountInterest(
                        loan.getOutstandingPrincipal(), loan.getAnnualInterestRate(), days);
                pendingCount++;
                totalAccrued = totalAccrued.add(accrued);
                items.add(new YearEndInterestItemResponse(
                        loan.getId(),
                        loan.getLoanNumber(),
                        loan.getLenderName(),
                        loan.getLoanType(),
                        safeMoney(loan.getOutstandingPrincipal()),
                        loan.getAnnualInterestRate(),
                        fromDate,
                        periodEnd,
                        days,
                        accrued,
                        false,
                        null,
                        null,
                        reversalDate
                ));
            }
        }

        return new YearEndInterestPreviewResponse(
                fy.getId(),
                fy.getCode(),
                periodEnd,
                reversalDate,
                totalAccrued.setScale(2, RoundingMode.HALF_UP),
                pendingCount,
                bookedCount,
                items
        );
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_POST)
    public YearEndInterestPreviewResponse bookYearEndInterest(Long tenantId, Long companyId, Long branchId,
                                                              BookYearEndInterestRequest request, String actor) {
        CompanyFiscalYear fy = resolveTargetFiscalYear(tenantId, companyId, request.fiscalYearId());
        LocalDate periodEnd = fy.getEndDateAd();
        LocalDate reversalDate = periodEnd.plusDays(1);

        validateBooksLockDate(tenantId, companyId, periodEnd,
                "Cannot book year-end interest on or before company books lock date");

        if (fy.isLocked()) {
            throw new ConflictException("Cannot book year-end interest into locked fiscal year: " + fy.getCode());
        }

        Long nextFiscalYearId = resolveNextFiscalYearId(tenantId, companyId, reversalDate);
        List<Loan> scopedLoans = loadScopedLoans(tenantId, companyId, branchId);
        Set<Long> requestedLoanIds = (request.loanIds() != null && !request.loanIds().isEmpty())
                ? new HashSet<>(request.loanIds())
                : null;

        if (requestedLoanIds != null) {
            Set<Long> scopedIds = scopedLoans.stream().map(Loan::getId).collect(Collectors.toSet());
            for (Long reqId : requestedLoanIds) {
                if (!scopedIds.contains(reqId)) {
                    throw new ResourceNotFoundException("Loan not found in active scope: " + reqId);
                }
            }
        }

        List<Loan> candidateLoans = scopedLoans.stream()
                .filter(l -> l.getStatus() == LoanStatus.ACTIVE)
                .filter(l -> safeMoney(l.getOutstandingPrincipal()).signum() > 0)
                .filter(l -> l.getDisbursementDate() == null || !l.getDisbursementDate().isAfter(periodEnd))
                .filter(l -> requestedLoanIds == null || requestedLoanIds.contains(l.getId()))
                .toList();

        boolean bookedAny = false;
        boolean sawAlreadyBooked = false;

        for (Loan loan : candidateLoans) {
            boolean alreadyBooked = yearEndAccrualRepository != null
                    && yearEndAccrualRepository.existsByTenantIdAndCompanyIdAndLoanIdAndFiscalYearId(
                    tenantId, companyId, loan.getId(), fy.getId());
            if (alreadyBooked) {
                sawAlreadyBooked = true;
                if (requestedLoanIds != null) {
                    throw new ConflictException(
                            "Year-end interest already booked for loan " + loan.getLoanNumber()
                                    + " in fiscal year " + fy.getCode());
                }
                continue;
            }

            LocalDate fromDate = resolveAccrualStartDate(tenantId, companyId, loan, periodEnd);
            long days = fromDate != null ? Math.max(0L, ChronoUnit.DAYS.between(fromDate, periodEnd)) : 0L;
            BigDecimal accrued = LoanAmortizationEngine.calculateDayCountInterest(
                    loan.getOutstandingPrincipal(), loan.getAnnualInterestRate(), days);
            if (accrued.signum() <= 0) {
                continue;
            }

            Long accrualVoucherId = null;
            Long reversalVoucherId = null;
            if (loanVoucherPort != null) {
                Optional<LoanVoucherPort.YearEndVoucherResult> result = loanVoucherPort.postYearEndAccrualAndReversal(
                        loan, fy.getId(), fy.getCode(), periodEnd, reversalDate, nextFiscalYearId, accrued, actor);
                if (result.isPresent()) {
                    accrualVoucherId = result.get().accrualVoucherId();
                    reversalVoucherId = result.get().reversalVoucherId();
                }
            }

            if (yearEndAccrualRepository != null) {
                LoanYearEndAccrual accrual = LoanYearEndAccrual.create(
                        tenantId,
                        companyId,
                        loan.getBranchId(),
                        fy.getId(),
                        loan.getId(),
                        fromDate,
                        periodEnd,
                        days,
                        loan.getOutstandingPrincipal(),
                        loan.getAnnualInterestRate(),
                        accrued,
                        accrualVoucherId,
                        reversalVoucherId,
                        reversalDate,
                        actor
                );
                yearEndAccrualRepository.save(accrual);
            }
            bookedAny = true;
        }

        if (!bookedAny && sawAlreadyBooked) {
            throw new ConflictException(
                    "Year-end interest has already been booked for fiscal year " + fy.getCode());
        }

        return getYearEndInterestPreview(tenantId, companyId, branchId, fy.getId());
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public LoanStatementResponse getLoanStatement(Long tenantId, Long companyId, Long loanId, Long fiscalYearId) {
        Loan loan = loadAuthorizedLoan(tenantId, companyId, loanId);
        CompanyFiscalYear fy = fiscalYearId != null
                ? resolveTargetFiscalYear(tenantId, companyId, fiscalYearId)
                : null;
        return buildLoanStatement(loan, fy);
    }

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public LoansSummaryReportResponse getLoansSummaryReport(Long tenantId, Long companyId,
                                                            Long branchId, Long fiscalYearId) {
        CompanyFiscalYear fy = null;
        if (fiscalYearId != null) {
            fy = resolveTargetFiscalYear(tenantId, companyId, fiscalYearId);
        } else if (fiscalYearRepository != null) {
            List<CompanyFiscalYear> years = fiscalYearRepository
                    .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            fy = years.stream().filter(CompanyFiscalYear::isActive).findFirst()
                    .orElse(years.isEmpty() ? null : years.get(0));
        }

        List<Loan> scopedLoans = loadScopedLoans(tenantId, companyId, branchId);
        LocalDate fromDate = fy != null && fy.getStartDateAd() != null
                ? fy.getStartDateAd()
                : LocalDate.now(NEPAL_ZONE);
        LocalDate toDate = fy != null && fy.getEndDateAd() != null
                ? fy.getEndDateAd()
                : LocalDate.now(NEPAL_ZONE);

        List<LoansReportRowResponse> rows = new ArrayList<>();
        BigDecimal totalOpening = ZERO_MONEY;
        BigDecimal totalReceived = ZERO_MONEY;
        BigDecimal totalRepaid = ZERO_MONEY;
        BigDecimal totalInterest = ZERO_MONEY;
        BigDecimal totalTds = ZERO_MONEY;
        BigDecimal totalClosing = ZERO_MONEY;
        BigDecimal totalShortTerm = ZERO_MONEY;
        BigDecimal totalLongTerm = ZERO_MONEY;

        for (Loan loan : scopedLoans) {
            LoanStatementResponse stmt = buildLoanStatement(loan, fy);
            BigDecimal closing = stmt.closingBalance();
            BigDecimal[] split = computeShortLongSplit(loan, closing, toDate);
            BigDecimal shortTerm = split[0];
            BigDecimal longTerm = split[1];

            totalOpening = totalOpening.add(stmt.openingBalance());
            totalReceived = totalReceived.add(stmt.totalReceived());
            totalRepaid = totalRepaid.add(stmt.totalPrincipalRepaid());
            totalInterest = totalInterest.add(stmt.totalInterest());
            totalTds = totalTds.add(stmt.totalTds());
            totalClosing = totalClosing.add(closing);
            totalShortTerm = totalShortTerm.add(shortTerm);
            totalLongTerm = totalLongTerm.add(longTerm);

            rows.add(new LoansReportRowResponse(
                    loan.getId(),
                    loan.getLoanNumber(),
                    loan.getLenderType(),
                    loan.getLenderName(),
                    loan.getLoanType(),
                    loan.getStatus(),
                    loan.getAnnualInterestRate(),
                    stmt.openingBalance(),
                    stmt.totalReceived(),
                    stmt.totalPrincipalRepaid(),
                    stmt.totalInterest(),
                    stmt.totalTds(),
                    closing,
                    shortTerm,
                    longTerm
            ));
        }

        return new LoansSummaryReportResponse(
                fy != null ? fy.getId() : null,
                fy != null ? fy.getCode() : "All Time",
                fromDate,
                toDate,
                totalOpening.setScale(2, RoundingMode.HALF_UP),
                totalReceived.setScale(2, RoundingMode.HALF_UP),
                totalRepaid.setScale(2, RoundingMode.HALF_UP),
                totalInterest.setScale(2, RoundingMode.HALF_UP),
                totalTds.setScale(2, RoundingMode.HALF_UP),
                totalClosing.setScale(2, RoundingMode.HALF_UP),
                totalShortTerm.setScale(2, RoundingMode.HALF_UP),
                totalLongTerm.setScale(2, RoundingMode.HALF_UP),
                rows
        );
    }

    private LoanStatementResponse buildLoanStatement(Loan loan, CompanyFiscalYear fy) {
        Long tenantId = loan.getTenantId();
        Long companyId = loan.getCompanyId();
        List<LoanPayment> allPayments = paymentRepository != null
                ? paymentRepository.findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateAscIdAsc(
                tenantId, companyId, loan.getId())
                : List.of();

        // Derive the exact balance imported/disbursed on disbursementDate so runningBalance
        // reconciles mathematically to loan.getOutstandingPrincipal().
        BigDecimal totalPostedPrincipalRepaidAll = allPayments.stream()
                .filter(p -> p.getStatus() == LoanPaymentStatus.POSTED)
                .filter(p -> p.getPaymentType() != LoanPaymentType.INTEREST_ADDED)
                .map(p -> safeMoney(p.getPrincipalAmount()))
                .reduce(ZERO_MONEY, BigDecimal::add);

        BigDecimal totalPostedNetCapitalizedAll = allPayments.stream()
                .filter(p -> p.getStatus() == LoanPaymentStatus.POSTED)
                .filter(p -> p.getPaymentType() == LoanPaymentType.INTEREST_ADDED)
                .map(p -> safeMoney(p.getInterestAmount()).subtract(safeMoney(p.getTdsAmount())).max(ZERO_MONEY))
                .reduce(ZERO_MONEY, BigDecimal::add);

        BigDecimal initialAtDisbursement = safeMoney(loan.getOutstandingPrincipal())
                .add(totalPostedPrincipalRepaidAll)
                .subtract(totalPostedNetCapitalizedAll)
                .max(ZERO_MONEY)
                .setScale(2, RoundingMode.HALF_UP);

        LocalDate today = LocalDate.now(NEPAL_ZONE);
        LocalDate maxPaymentDate = allPayments.stream()
                .map(LoanPayment::getPaymentDate)
                .max(LocalDate::compareTo)
                .orElse(loan.getDisbursementDate());

        LocalDate fromDate = (fy != null && fy.getStartDateAd() != null)
                ? fy.getStartDateAd()
                : loan.getDisbursementDate();
        LocalDate toDate = (fy != null && fy.getEndDateAd() != null)
                ? fy.getEndDateAd()
                : (maxPaymentDate != null && maxPaymentDate.isAfter(today) ? maxPaymentDate : today);

        BigDecimal openingBalance = ZERO_MONEY;
        if (loan.getDisbursementDate() != null && loan.getDisbursementDate().isBefore(fromDate)) {
            openingBalance = initialAtDisbursement;
            for (LoanPayment p : allPayments) {
                if (p.getStatus() != LoanPaymentStatus.POSTED || !p.getPaymentDate().isBefore(fromDate)) {
                    continue;
                }
                if (p.getPaymentType() == LoanPaymentType.INTEREST_ADDED) {
                    BigDecimal cap = safeMoney(p.getInterestAmount()).subtract(safeMoney(p.getTdsAmount())).max(ZERO_MONEY);
                    openingBalance = openingBalance.add(cap).setScale(2, RoundingMode.HALF_UP);
                } else {
                    openingBalance = openingBalance.subtract(safeMoney(p.getPrincipalAmount())).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
                }
            }
        }

        List<LoanStatementLineResponse> lines = new ArrayList<>();
        BigDecimal runningBalance = openingBalance;
        BigDecimal totalReceived = ZERO_MONEY;
        BigDecimal totalPrincipalRepaid = ZERO_MONEY;
        BigDecimal totalInterest = ZERO_MONEY;
        BigDecimal totalTds = ZERO_MONEY;

        boolean includeDisbursement = loan.getDisbursementDate() != null
                && !loan.getDisbursementDate().isBefore(fromDate)
                && !loan.getDisbursementDate().isAfter(toDate);
        boolean disbursementEmitted = false;

        if (includeDisbursement && initialAtDisbursement.signum() > 0) {
            // Emit disbursement before any same-day or later payments
            boolean hasEarlierPayment = false; // payments cannot pre-date disbursement normally, but preserve date order
            for (LoanPayment p : allPayments) {
                if (p.getPaymentDate().isBefore(loan.getDisbursementDate())) {
                    hasEarlierPayment = true;
                    break;
                }
            }
            if (!hasEarlierPayment) {
                runningBalance = runningBalance.add(initialAtDisbursement).setScale(2, RoundingMode.HALF_UP);
                totalReceived = totalReceived.add(initialAtDisbursement);
                lines.add(new LoanStatementLineResponse(
                        loan.getDisbursementDate(),
                        loan.getLoanNumber(),
                        "DISBURSEMENT",
                        loan.getDisbursementMode() == DisbursementMode.OPENING_BALANCE
                                ? "Opening loan balance brought forward"
                                : "Loan disbursed (" + loan.getDisbursementMode() + ")",
                        initialAtDisbursement,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        runningBalance
                ));
                disbursementEmitted = true;
            }
        }

        for (LoanPayment p : allPayments) {
            if (p.getPaymentDate().isBefore(fromDate) || p.getPaymentDate().isAfter(toDate)) {
                continue;
            }
            if (includeDisbursement && !disbursementEmitted && initialAtDisbursement.signum() > 0
                    && !p.getPaymentDate().isBefore(loan.getDisbursementDate())) {
                runningBalance = runningBalance.add(initialAtDisbursement).setScale(2, RoundingMode.HALF_UP);
                totalReceived = totalReceived.add(initialAtDisbursement);
                lines.add(new LoanStatementLineResponse(
                        loan.getDisbursementDate(),
                        loan.getLoanNumber(),
                        "DISBURSEMENT",
                        loan.getDisbursementMode() == DisbursementMode.OPENING_BALANCE
                                ? "Opening loan balance brought forward"
                                : "Loan disbursed (" + loan.getDisbursementMode() + ")",
                        initialAtDisbursement,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        ZERO_MONEY,
                        runningBalance
                ));
                disbursementEmitted = true;
            }

            BigDecimal pPrincipal = safeMoney(p.getPrincipalAmount());
            BigDecimal pInterest = safeMoney(p.getInterestAmount());
            BigDecimal pPenal = safeMoney(p.getPenalCharges());
            BigDecimal pTds = safeMoney(p.getTdsAmount());
            BigDecimal pNet = safeMoney(p.getNetAmountPaid());

            if (p.getPaymentType() == LoanPaymentType.INTEREST_ADDED) {
                BigDecimal netCap = pInterest.subtract(pTds).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
                runningBalance = runningBalance.add(netCap).setScale(2, RoundingMode.HALF_UP);
                lines.add(new LoanStatementLineResponse(
                        p.getPaymentDate(),
                        p.getPaymentNumber(),
                        p.getPaymentType().name(),
                        "Accrued interest added to balance",
                        netCap,
                        ZERO_MONEY,
                        pInterest,
                        ZERO_MONEY,
                        pTds,
                        ZERO_MONEY,
                        runningBalance
                ));

                if (p.getStatus() == LoanPaymentStatus.CANCELLED) {
                    runningBalance = runningBalance.subtract(netCap).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
                    lines.add(new LoanStatementLineResponse(
                            p.getPaymentDate(),
                            p.getPaymentNumber() + "-REV",
                            "REVERSAL",
                            "Cancelled interest capitalization " + p.getPaymentNumber(),
                            netCap.negate(),
                            ZERO_MONEY,
                            pInterest.negate(),
                            ZERO_MONEY,
                            pTds.negate(),
                            ZERO_MONEY,
                            runningBalance
                    ));
                } else {
                    totalReceived = totalReceived.add(netCap);
                    totalInterest = totalInterest.add(pInterest);
                    totalTds = totalTds.add(pTds);
                }
            } else {
                runningBalance = runningBalance.subtract(pPrincipal).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
                lines.add(new LoanStatementLineResponse(
                        p.getPaymentDate(),
                        p.getPaymentNumber(),
                        p.getPaymentType().name(),
                        p.getPaymentType() == LoanPaymentType.INSTALMENT ? "Instalment payment" : "Extra principal repayment",
                        ZERO_MONEY,
                        pPrincipal,
                        pInterest,
                        pPenal,
                        pTds,
                        pNet,
                        runningBalance
                ));

                if (p.getStatus() == LoanPaymentStatus.CANCELLED) {
                    runningBalance = runningBalance.add(pPrincipal).setScale(2, RoundingMode.HALF_UP);
                    lines.add(new LoanStatementLineResponse(
                            p.getPaymentDate(),
                            p.getPaymentNumber() + "-REV",
                            "REVERSAL",
                            "Cancelled payment " + p.getPaymentNumber(),
                            ZERO_MONEY,
                            pPrincipal.negate(),
                            pInterest.negate(),
                            pPenal.negate(),
                            pTds.negate(),
                            pNet.negate(),
                            runningBalance
                    ));
                } else {
                    totalPrincipalRepaid = totalPrincipalRepaid.add(pPrincipal);
                    totalInterest = totalInterest.add(pInterest);
                    totalTds = totalTds.add(pTds);
                }
            }
        }

        if (includeDisbursement && !disbursementEmitted && initialAtDisbursement.signum() > 0) {
            runningBalance = runningBalance.add(initialAtDisbursement).setScale(2, RoundingMode.HALF_UP);
            totalReceived = totalReceived.add(initialAtDisbursement);
            lines.add(new LoanStatementLineResponse(
                    loan.getDisbursementDate(),
                    loan.getLoanNumber(),
                    "DISBURSEMENT",
                    loan.getDisbursementMode() == DisbursementMode.OPENING_BALANCE
                            ? "Opening loan balance brought forward"
                            : "Loan disbursed (" + loan.getDisbursementMode() + ")",
                    initialAtDisbursement,
                    ZERO_MONEY,
                    ZERO_MONEY,
                    ZERO_MONEY,
                    ZERO_MONEY,
                    ZERO_MONEY,
                    runningBalance
            ));
        }

        return new LoanStatementResponse(
                loan.getId(),
                loan.getLoanNumber(),
                loan.getLenderName(),
                loan.getLoanType(),
                loan.getCurrencyCode(),
                fy != null ? fy.getId() : null,
                fy != null ? fy.getCode() : "All Time",
                fromDate,
                toDate,
                openingBalance.setScale(2, RoundingMode.HALF_UP),
                lines,
                totalReceived.setScale(2, RoundingMode.HALF_UP),
                totalPrincipalRepaid.setScale(2, RoundingMode.HALF_UP),
                totalInterest.setScale(2, RoundingMode.HALF_UP),
                totalTds.setScale(2, RoundingMode.HALF_UP),
                runningBalance.setScale(2, RoundingMode.HALF_UP)
        );
    }

    private BigDecimal[] computeShortLongSplit(Loan loan, BigDecimal closingBalance, LocalDate asOfDate) {
        BigDecimal balance = safeMoney(closingBalance);
        if (loan.getStatus() == LoanStatus.CLOSED || balance.signum() <= 0) {
            return new BigDecimal[]{ZERO_MONEY, ZERO_MONEY};
        }
        if (loan.getLoanType() == LoanType.OVERDRAFT) {
            return new BigDecimal[]{balance, ZERO_MONEY};
        }

        int postedInstalments = countPostedInstalments(loan.getTenantId(), loan.getCompanyId(), loan.getId());
        int totalPaid = (loan.getInstalmentsPaidOpening() != null ? loan.getInstalmentsPaidOpening() : 0) + postedInstalments;
        int remainingMonths = Math.max(0, (loan.getTenureMonths() != null ? loan.getTenureMonths() : 0) - totalPaid);
        if (remainingMonths <= 0) {
            return new BigDecimal[]{balance, ZERO_MONEY};
        }

        LocalDate firstDue = loan.getFirstDueDate() != null
                ? loan.getFirstDueDate().plusMonths(postedInstalments)
                : loan.getDisbursementDate().plusMonths(1L + postedInstalments);

        List<LoanScheduleLine> schedule = LoanAmortizationEngine.generateSchedule(new LoanScheduleParams(
                loan.getLoanType(),
                balance,
                loan.getAnnualInterestRate(),
                remainingMonths,
                totalPaid + 1,
                firstDue,
                loan.getEmiAmount(),
                asOfDate
        ));

        int monthsInYear = Math.min(12, schedule.size());
        BigDecimal shortTerm = ZERO_MONEY;
        for (int i = 0; i < monthsInYear; i++) {
            shortTerm = shortTerm.add(schedule.get(i).principal());
        }
        shortTerm = shortTerm.min(balance).setScale(2, RoundingMode.HALF_UP);
        BigDecimal longTerm = balance.subtract(shortTerm).max(ZERO_MONEY).setScale(2, RoundingMode.HALF_UP);
        return new BigDecimal[]{shortTerm, longTerm};
    }

    private LocalDate resolveAccrualStartDate(Long tenantId, Long companyId, Loan loan, LocalDate periodEnd) {
        if (paymentRepository != null) {
            List<LoanPayment> payments = paymentRepository
                    .findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateDescIdDesc(tenantId, companyId, loan.getId());
            Optional<LocalDate> lastPayDate = payments.stream()
                    .filter(p -> p.getStatus() == LoanPaymentStatus.POSTED)
                    .filter(p -> p.getPaymentType() == LoanPaymentType.INSTALMENT
                            || p.getPaymentType() == LoanPaymentType.INTEREST_ADDED)
                    .map(LoanPayment::getPaymentDate)
                    .filter(d -> d != null && !d.isAfter(periodEnd))
                    .max(LocalDate::compareTo);
            if (lastPayDate.isPresent()) {
                return lastPayDate.get();
            }
        }
        return loan.getDisbursementDate();
    }

    private Map<Long, LoanYearEndAccrual> loadExistingAccrualsByLoan(Long tenantId, Long companyId, Long fiscalYearId) {
        if (yearEndAccrualRepository == null || fiscalYearId == null) {
            return Map.of();
        }
        return yearEndAccrualRepository.findByTenantIdAndCompanyIdAndFiscalYearId(tenantId, companyId, fiscalYearId)
                .stream()
                .collect(Collectors.toMap(LoanYearEndAccrual::getLoanId, Function.identity(), (a, b) -> a));
    }

    private CompanyFiscalYear resolveTargetFiscalYear(Long tenantId, Long companyId, Long fiscalYearId) {
        if (fiscalYearRepository == null) {
            throw new ValidationException("Fiscal year repository is not available");
        }
        if (fiscalYearId != null) {
            CompanyFiscalYear fy = fiscalYearRepository
                    .findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                    .orElseThrow(() -> new ResourceNotFoundException("Fiscal year not found: " + fiscalYearId));
            if (fy.getEndDateAd() == null) {
                throw new ValidationException("Fiscal year " + fy.getCode() + " does not have an endDateAd configured");
            }
            return fy;
        }
        List<CompanyFiscalYear> years = fiscalYearRepository
                .findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
        return years.stream()
                .filter(CompanyFiscalYear::isActive)
                .findFirst()
                .or(() -> years.stream().findFirst())
                .filter(fy -> fy.getEndDateAd() != null)
                .orElseThrow(() -> new ResourceNotFoundException("No active fiscal year configured for company " + companyId));
    }

    private Long resolveNextFiscalYearId(Long tenantId, Long companyId, LocalDate nextStartDate) {
        if (fiscalYearRepository == null || nextStartDate == null) {
            return null;
        }
        try {
            return fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId)
                    .stream()
                    .filter(fy -> nextStartDate.equals(fy.getStartDateAd()) || fy.isDateWithinFiscalPeriod(nextStartDate))
                    .map(CompanyFiscalYear::getId)
                    .findFirst()
                    .orElse(null);
        } catch (Exception ignored) {
            return null;
        }
    }

    private List<Loan> loadScopedLoans(Long tenantId, Long companyId, Long branchId) {
        Long effectiveBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(branchId, true)
                : (branchId != null ? branchId : BranchReadScope.resolveReadBranchId());

        return effectiveBranch != null
                ? loanRepository.findByTenantIdAndCompanyIdAndBranchIdOrderByDisbursementDateDescIdDesc(tenantId, companyId, effectiveBranch)
                : loanRepository.findByTenantIdAndCompanyIdOrderByDisbursementDateDescIdDesc(tenantId, companyId);
    }

    private Loan loadAuthorizedLoan(Long tenantId, Long companyId, Long id) {
        Loan loan = loanRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && loan.getBranchId() != null
                && !selectedBranch.equals(loan.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Loan " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && loan.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(loan.getBranchId());
        }
        return loan;
    }

    private LoanDetailResponse buildLoanDetailResponse(Loan loan) {
        Long tenantId = loan.getTenantId();
        Long companyId = loan.getCompanyId();
        LocalDate today = LocalDate.now(NEPAL_ZONE);
        int postedInstalments = countPostedInstalments(tenantId, companyId, loan.getId());
        List<LoanScheduleLine> schedule = computeRemainingSchedule(loan, postedInstalments, today);
        LoanResponse loanResponse = toLoanResponse(loan, postedInstalments, schedule);

        List<LoanRateHistoryResponse> history = rateHistoryRepository
                .findByTenantIdAndCompanyIdAndLoanIdOrderByEffectiveDateAscIdAsc(tenantId, companyId, loan.getId())
                .stream()
                .map(h -> new LoanRateHistoryResponse(
                        h.getId(),
                        h.getEffectiveDate(),
                        h.getBaseRate(),
                        h.getPremiumRate(),
                        h.getAnnualInterestRate(),
                        h.getRecalculatedEmi(),
                        h.getReason()
                ))
                .toList();

        List<LoanPaymentResponse> payments = paymentRepository
                .findByTenantIdAndCompanyIdAndLoanIdOrderByPaymentDateDescIdDesc(tenantId, companyId, loan.getId())
                .stream()
                .map(this::toPaymentResponse)
                .toList();

        return new LoanDetailResponse(loanResponse, schedule, history, payments);
    }

    private void validateBooksLockDate(Long tenantId, Long companyId, LocalDate txDate, String messagePrefix) {
        if (companyRepository == null || txDate == null) {
            return;
        }
        Company company = companyRepository.findByTenantIdAndId(tenantId, companyId)
                .or(() -> companyRepository.findById(companyId))
                .orElse(null);
        if (company != null && company.getBooksLockDate() != null
                && !txDate.isAfter(company.getBooksLockDate())) {
            throw new ConflictException(messagePrefix + " (" + company.getBooksLockDate() + ").");
        }
    }

    private Long resolveFiscalYearId(Long tenantId, Long companyId, LocalDate date, Long requestedFiscalYearId) {
        if (requestedFiscalYearId != null) {
            if (requestedFiscalYearId <= 0) {
                throw new ValidationException("Fiscal year ID must be positive: " + requestedFiscalYearId);
            }
            if (fiscalYearRepository != null) {
                CompanyFiscalYear fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(
                                tenantId, companyId, requestedFiscalYearId)
                        .orElseThrow(() -> new ValidationException(
                                "Fiscal year " + requestedFiscalYearId + " does not belong to company " + companyId));
                if (fy.isLocked()) {
                    throw new ConflictException("Cannot create loan in locked fiscal year: " + fy.getCode());
                }
            }
            return requestedFiscalYearId;
        }
        if (fiscalYearRepository == null || date == null) {
            return null;
        }
        try {
            List<CompanyFiscalYear> years = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            for (CompanyFiscalYear fy : years) {
                if (fy.isDateWithinFiscalPeriod(date)) {
                    return fy.getId();
                }
            }
        } catch (Exception ex) {
            log.debug("Could not resolve fiscal year for date {}: {}", date, ex.getMessage());
        }
        return null;
    }

    private BigDecimal resolveAnnualRate(BigDecimal baseRate, BigDecimal premiumRate, BigDecimal explicitAnnualRate) {
        if (explicitAnnualRate != null) {
            return explicitAnnualRate.setScale(4, RoundingMode.HALF_UP);
        }
        return baseRate.add(premiumRate).setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal resolveEmiAmount(LoanType loanType, BigDecimal principal,
                                        BigDecimal annualRate, int tenureMonths, BigDecimal overrideEmi) {
        if (overrideEmi != null && overrideEmi.signum() > 0) {
            return overrideEmi.setScale(2, RoundingMode.HALF_UP);
        }
        if (loanType == LoanType.OVERDRAFT || tenureMonths <= 0) {
            return ZERO_MONEY;
        }
        if (loanType == LoanType.INTEREST_ONLY) {
            if (annualRate == null || annualRate.signum() <= 0) {
                return ZERO_MONEY;
            }
            return principal.multiply(annualRate).divide(TWELVE_HUNDRED, 2, RoundingMode.HALF_UP);
        }
        return LoanAmortizationEngine.calculateEmi(principal, annualRate, tenureMonths);
    }

    private String resolveLoanNumber(Long tenantId, Long companyId, Long branchId,
                                     LocalDate disbursementDate, Long fiscalYearId, String requestedNumber) {
        if (requestedNumber != null && !requestedNumber.isBlank()) {
            String normalized = requestedNumber.trim().toUpperCase();
            if (loanRepository.existsByTenantIdAndCompanyIdAndLoanNumber(tenantId, companyId, normalized)) {
                throw new ConflictException("Loan number already exists: " + normalized);
            }
            return normalized;
        }
        String periodKey = resolvePeriodKey(tenantId, companyId, disbursementDate, fiscalYearId);
        if (documentNumberService != null) {
            String generated = documentNumberService.nextNumber(
                    tenantId, companyId, branchId, "LOAN", periodKey, "LN-" + periodKey + "-");
            if (generated != null && !generated.isBlank()) {
                return generated;
            }
        }
        return "LN-" + periodKey + "-" + System.currentTimeMillis() % 1_000_000L;
    }

    private String resolvePaymentNumber(Long tenantId, Long companyId) {
        if (documentNumberService != null) {
            String generated = documentNumberService.nextNumber(
                    tenantId, companyId, 0L, "LOAN_PAYMENT", "ALL", "LP-", 1);
            if (generated != null && !generated.isBlank()) {
                return generated;
            }
        }
        return "LP-" + (System.currentTimeMillis() % 1_000_000L);
    }

    private String resolvePeriodKey(Long tenantId, Long companyId, LocalDate date, Long fiscalYearId) {
        LocalDate effectiveDate = date != null ? date : LocalDate.now(NEPAL_ZONE);
        if (fiscalYearRepository != null && fiscalYearId != null) {
            try {
                Optional<CompanyFiscalYear> fy = fiscalYearRepository.findByTenantIdAndCompanyIdAndId(
                        tenantId, companyId, fiscalYearId);
                if (fy.isPresent()) {
                    return fy.get().getCode().replaceAll("[^a-zA-Z0-9-]", "");
                }
            } catch (Exception ignored) {
            }
        }
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(effectiveDate);
            int startYear = bs.month() >= 4 ? bs.year() : bs.year() - 1;
            return startYear + "-" + String.format("%02d", (startYear + 1) % 100);
        } catch (Exception ex) {
            return String.valueOf(effectiveDate.getYear());
        }
    }

    private int countPostedInstalments(Long tenantId, Long companyId, Long loanId) {
        if (paymentRepository == null || loanId == null) {
            return 0;
        }
        return (int) paymentRepository.countByTenantIdAndCompanyIdAndLoanIdAndPaymentTypeAndStatus(
                tenantId, companyId, loanId, LoanPaymentType.INSTALMENT, LoanPaymentStatus.POSTED);
    }

    private List<LoanScheduleLine> computeRemainingSchedule(Loan loan, int postedInstalments, LocalDate asOfDate) {
        if (loan.getStatus() == LoanStatus.CLOSED
                || loan.getLoanType() == LoanType.OVERDRAFT
                || loan.getOutstandingPrincipal() == null
                || loan.getOutstandingPrincipal().signum() <= 0) {
            return List.of();
        }
        int totalPaid = (loan.getInstalmentsPaidOpening() != null ? loan.getInstalmentsPaidOpening() : 0) + postedInstalments;
        int totalTenure = loan.getTenureMonths() != null ? loan.getTenureMonths() : 0;
        int remainingMonths = Math.max(0, totalTenure - totalPaid);
        if (remainingMonths <= 0) {
            return List.of();
        }
        LocalDate baseDueDate = loan.getFirstDueDate() != null
                ? loan.getFirstDueDate()
                : loan.getDisbursementDate().plusMonths(1);
        LocalDate nextDueDate = baseDueDate.plusMonths(postedInstalments);

        LoanScheduleParams params = new LoanScheduleParams(
                loan.getLoanType(),
                loan.getOutstandingPrincipal(),
                loan.getAnnualInterestRate(),
                remainingMonths,
                totalPaid + 1,
                nextDueDate,
                loan.getEmiAmount(),
                asOfDate
        );
        return LoanAmortizationEngine.generateSchedule(params);
    }

    private LoanResponse toLoanResponse(Loan loan, int postedInstalments, LocalDate today) {
        List<LoanScheduleLine> schedule = computeRemainingSchedule(loan, postedInstalments, today);
        return toLoanResponse(loan, postedInstalments, schedule);
    }

    private LoanResponse toLoanResponse(Loan loan, int postedInstalments, List<LoanScheduleLine> schedule) {
        int openingPaid = loan.getInstalmentsPaidOpening() != null ? loan.getInstalmentsPaidOpening() : 0;
        int paidTotal = openingPaid + postedInstalments;
        LocalDate nextDue = schedule.isEmpty() ? null : schedule.get(0).dueDate();
        boolean overdue = schedule.stream().anyMatch(LoanScheduleLine::overdue);

        return new LoanResponse(
                loan.getId(),
                loan.getTenantId(),
                loan.getCompanyId(),
                loan.getBranchId(),
                loan.getFiscalYearId(),
                loan.getLoanNumber(),
                loan.getLenderType(),
                loan.getLenderName(),
                loan.getLenderPan(),
                loan.getLoanType(),
                loan.getDisbursementMode(),
                loan.getLedgerAccountId(),
                loan.getLinkedPurchaseBillId(),
                loan.getPrincipalAmount(),
                loan.getOutstandingPrincipal(),
                loan.getSanctionedLimit(),
                loan.getProcessingFee(),
                loan.getBaseRate(),
                loan.getPremiumRate(),
                loan.getAnnualInterestRate(),
                loan.getTenureMonths(),
                openingPaid,
                paidTotal,
                schedule.size(),
                loan.getDisbursementDate(),
                loan.getFirstDueDate(),
                nextDue,
                loan.getEmiAmount(),
                Boolean.TRUE.equals(loan.getWithholdTdsOnInterest()),
                loan.getTdsRate(),
                loan.getCurrencyCode(),
                loan.getStatus(),
                overdue,
                loan.getNotes(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }

    private LoanPaymentResponse toPaymentResponse(LoanPayment p) {
        return new LoanPaymentResponse(
                p.getId(),
                p.getLoanId(),
                p.getPaymentNumber(),
                p.getPaymentType(),
                p.getPaymentDate(),
                p.getPrincipalAmount(),
                p.getInterestAmount(),
                p.getPenalCharges(),
                p.getTdsAmount(),
                p.getNetAmountPaid(),
                p.getBankAccountId(),
                p.getBankReference(),
                p.getVoucherId(),
                Boolean.TRUE.equals(p.getTdsDeposited()),
                p.getStatus()
        );
    }

    private LoanKpiSummary buildSummary(List<LoanResponse> loans) {
        List<LoanResponse> activeLoans = loans.stream()
                .filter(l -> l.status() == LoanStatus.ACTIVE)
                .toList();

        BigDecimal totalOwed = activeLoans.stream()
                .map(LoanResponse::outstandingPrincipal)
                .reduce(ZERO_MONEY, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal monthlyInstalments = activeLoans.stream()
                .map(LoanResponse::emiAmount)
                .reduce(ZERO_MONEY, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        int overdueCount = (int) activeLoans.stream()
                .filter(LoanResponse::overdue)
                .count();

        LoanKpiSummary.NextInstalmentInfo nextInstalment = activeLoans.stream()
                .filter(l -> l.nextDueDate() != null)
                .min(Comparator.comparing(LoanResponse::nextDueDate))
                .map(l -> new LoanKpiSummary.NextInstalmentInfo(
                        l.id(),
                        l.loanNumber(),
                        l.lenderName(),
                        l.nextDueDate(),
                        l.emiAmount()
                ))
                .orElse(null);

        return new LoanKpiSummary(totalOwed, monthlyInstalments, overdueCount, nextInstalment);
    }

    private static BigDecimal safeMoney(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
