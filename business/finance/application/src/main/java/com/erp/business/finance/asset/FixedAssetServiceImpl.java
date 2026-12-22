package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.*;
import com.erp.business.finance.domain.*;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.tenancy.BranchContext;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.domain.exception.MissingBranchContextException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.shared.numbering.DocumentNumberService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class FixedAssetServiceImpl implements FixedAssetService {

    private final FixedAssetRepository assetRepository;
    private final AccountRepository accountRepository;
    private final AccountGroupRepository groupRepository;
    private final JournalVoucherRepository voucherRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final DocumentNumberService documentNumberService;

    private BranchScopeGuard branchScopeGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    private com.erp.platform.business.context.BusinessContextAccessor context;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setContext(com.erp.platform.business.context.BusinessContextAccessor context) {
        this.context = context;
    }

    private static final BigDecimal FACTOR_ONE = BigDecimal.ONE;
    private static final BigDecimal FACTOR_TWO_THIRDS = new BigDecimal("2").divide(new BigDecimal("3"), 6, RoundingMode.HALF_UP);
    private static final BigDecimal FACTOR_ONE_THIRD = new BigDecimal("1").divide(new BigDecimal("3"), 6, RoundingMode.HALF_UP);

    @Override
    public FixedAssetResponse createAsset(Long tenantId, Long companyId, CreateFixedAssetRequest request) {
        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(request.branchId())
                : request.branchId();

        String code = request.assetCode().trim().toUpperCase();
        if (assetRepository.existsByTenantIdAndCompanyIdAndAssetCode(tenantId, companyId, code)) {
            throw new IllegalArgumentException("Fixed asset code already exists: " + code);
        }

        FixedAsset asset = FixedAsset.create(
                tenantId,
                companyId,
                branchId,
                code,
                request.name(),
                request.description(),
                request.pool(),
                request.purchaseDate(),
                request.originalCost(),
                request.salvageValue(),
                request.usefulLifeYears()
        );

        FixedAsset saved = assetRepository.save(asset);
        return FixedAssetResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public FixedAssetResponse getAssetById(Long tenantId, Long companyId, Long id) {
        FixedAsset asset = assetRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Fixed asset not found: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && asset.getBranchId() != null
                && !selectedBranch.equals(asset.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Fixed asset " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && asset.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(asset.getBranchId());
        }

        return FixedAssetResponse.from(asset);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FixedAssetResponse> listAssets(Long tenantId, Long companyId, DepreciationPool pool) {
        Long selectedBranch = branchScopeGuard != null
                ? branchScopeGuard.requireReadableBranch()
                : BranchReadScope.resolveReadBranchId();
        List<FixedAsset> assets = pool != null
                ? assetRepository.findByTenantIdAndCompanyIdAndDepreciationPoolAndStatusAndBranchOrNull(
                        tenantId, companyId, pool, FixedAssetStatus.ACTIVE, selectedBranch)
                : assetRepository.findByTenantIdAndCompanyIdAndBranchOrNull(tenantId, companyId, selectedBranch);

        return assets.stream().map(FixedAssetResponse::from).toList();
    }

    @Override
    public FixedAssetResponse disposeAsset(Long tenantId, Long companyId, Long id, DisposeFixedAssetRequest request) {
        FixedAsset asset = assetRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new IllegalArgumentException("Fixed asset not found: " + id));

        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && asset.getBranchId() != null
                && !selectedBranch.equals(asset.getBranchId())) {
            throw new UnauthorizedBranchAccessException(
                    "Fixed asset " + id + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && asset.getBranchId() != null) {
            branchScopeGuard.assertBranchAccess(asset.getBranchId());
        }

        if (asset.getStatus() != FixedAssetStatus.ACTIVE) {
            throw new IllegalStateException("Fixed asset " + asset.getAssetCode() + " is already " + asset.getStatus());
        }

        asset.dispose(request.disposalDate(), request.disposalProceeds(), request.notes());
        FixedAsset saved = assetRepository.save(asset);
        return FixedAssetResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DepreciationScheduleResponse> calculateDepreciationSchedule(Long tenantId, Long companyId, String fiscalYearCode) {
        return calculateDepreciationSchedule(tenantId, companyId, fiscalYearCode, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DepreciationScheduleResponse> calculateDepreciationSchedule(Long tenantId, Long companyId, String fiscalYearCode, Long branchId) {
        Long effectiveBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(branchId, true)
                : (branchId != null ? branchId : BranchReadScope.resolveReadBranchId());

        CompanyFiscalYear fiscalYear = resolveFiscalYear(tenantId, companyId, fiscalYearCode);
        LocalDate fyStartDate = (fiscalYear != null && fiscalYear.getStartDateAd() != null)
                ? fiscalYear.getStartDateAd()
                : LocalDate.of(LocalDate.now().getYear(), 7, 16);
        LocalDate fyEndDate = (fiscalYear != null && fiscalYear.getEndDateAd() != null)
                ? fiscalYear.getEndDateAd()
                : LocalDate.of(LocalDate.now().getYear() + 1, 7, 15);

        List<FixedAsset> allAssets = assetRepository.findByTenantIdAndCompanyId(tenantId, companyId);

        if (effectiveBranch != null) {
            allAssets = allAssets.stream()
                    .filter(a -> a.getBranchId() == null || effectiveBranch.equals(a.getBranchId()))
                    .toList();
        }

        for (FixedAsset asset : allAssets) {
            if (asset.getBranchId() != null) {
                if (effectiveBranch != null && !effectiveBranch.equals(asset.getBranchId())) {
                    throw new UnauthorizedBranchAccessException(
                            "Fixed asset " + asset.getId() + " does not belong to branch " + effectiveBranch);
                }
                if (branchScopeGuard != null) {
                    branchScopeGuard.assertBranchAccess(tenantId, companyId, asset.getBranchId());
                }
            }
        }

        List<DepreciationScheduleResponse> schedules = new ArrayList<>();
        for (DepreciationPool pool : DepreciationPool.values()) {
            List<FixedAsset> poolAssets = allAssets.stream()
                    .filter(a -> a.getDepreciationPool() == pool)
                    .toList();

            BigDecimal openingWdv = BigDecimal.ZERO;
            BigDecimal additionsDuringYear = BigDecimal.ZERO;
            BigDecimal admissibleAdditions = BigDecimal.ZERO;
            BigDecimal unabsorbedAdditions = BigDecimal.ZERO;
            BigDecimal disposalsDuringYear = BigDecimal.ZERO;

            for (FixedAsset asset : poolAssets) {
                LocalDate pDate = asset.getPurchaseDate();
                boolean isAddition = pDate != null && (pDate.isEqual(fyStartDate) || (pDate.isAfter(fyStartDate) && !pDate.isAfter(fyEndDate)));

                if (!isAddition) {
                    openingWdv = openingWdv.add(asset.getOpeningWdv() != null ? asset.getOpeningWdv() : BigDecimal.ZERO);
                } else {
                    BigDecimal cost = asset.getOriginalCost();
                    additionsDuringYear = additionsDuringYear.add(cost);

                    // Nepal Mid-Year Rule: determine admissible factor based on Bikram Sambat purchase month
                    BigDecimal admissibleFactor = computeAdmissibleFactor(pDate);
                    BigDecimal admissiblePart = cost.multiply(admissibleFactor).setScale(4, RoundingMode.HALF_UP);
                    BigDecimal unabsorbedPart = cost.subtract(admissiblePart);

                    admissibleAdditions = admissibleAdditions.add(admissiblePart);
                    unabsorbedAdditions = unabsorbedAdditions.add(unabsorbedPart);
                }

                if (asset.getStatus() == FixedAssetStatus.DISPOSED && asset.getDisposalDate() != null) {
                    if (!asset.getDisposalDate().isBefore(fyStartDate) && !asset.getDisposalDate().isAfter(fyEndDate)) {
                        BigDecimal proceeds = asset.getDisposalProceeds() != null ? asset.getDisposalProceeds() : BigDecimal.ZERO;
                        disposalsDuringYear = disposalsDuringYear.add(proceeds);
                    }
                }
            }

            BigDecimal depreciationBase = openingWdv.add(admissibleAdditions).subtract(disposalsDuringYear);
            if (depreciationBase.compareTo(BigDecimal.ZERO) < 0) {
                depreciationBase = BigDecimal.ZERO;
            }

            BigDecimal rate = pool.getDefaultRate();
            BigDecimal depreciationAmount = BigDecimal.ZERO;

            if (pool.isDiminishingBalance()) {
                depreciationAmount = depreciationBase.multiply(rate).setScale(4, RoundingMode.HALF_UP);
            } else {
                // Block E: Intangible straight-line
                for (FixedAsset asset : poolAssets) {
                    if (asset.getStatus() == FixedAssetStatus.ACTIVE && asset.getUsefulLifeYears() != null && asset.getUsefulLifeYears() > 0) {
                        BigDecimal annualDep = asset.getOriginalCost().divide(BigDecimal.valueOf(asset.getUsefulLifeYears()), 4, RoundingMode.HALF_UP);
                        depreciationAmount = depreciationAmount.add(annualDep);
                    }
                }
                if (depreciationAmount.compareTo(depreciationBase) > 0) {
                    depreciationAmount = depreciationBase;
                }
            }

            BigDecimal closingWdv = depreciationBase.subtract(depreciationAmount).add(unabsorbedAdditions);
            if (closingWdv.compareTo(BigDecimal.ZERO) < 0) {
                closingWdv = BigDecimal.ZERO;
            }

            schedules.add(new DepreciationScheduleResponse(
                    pool,
                    pool.getDescription(),
                    rate,
                    openingWdv.setScale(2, RoundingMode.HALF_UP),
                    additionsDuringYear.setScale(2, RoundingMode.HALF_UP),
                    admissibleAdditions.setScale(2, RoundingMode.HALF_UP),
                    unabsorbedAdditions.setScale(2, RoundingMode.HALF_UP),
                    disposalsDuringYear.setScale(2, RoundingMode.HALF_UP),
                    depreciationBase.setScale(2, RoundingMode.HALF_UP),
                    depreciationAmount.setScale(2, RoundingMode.HALF_UP),
                    closingWdv.setScale(2, RoundingMode.HALF_UP),
                    poolAssets.size()
            ));
        }

        return schedules;
    }

    @Override
    public DepreciationRunResponse postDepreciationVoucher(Long tenantId, Long companyId, String fiscalYearCode, Long branchId) {
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (branchId != null) {
            if (branchScopeGuard != null) {
                branchScopeGuard.assertBranchAccess(tenantId, companyId, branchId);
            }
            if (selectedBranch != null && !selectedBranch.equals(branchId)) {
                throw new UnauthorizedBranchAccessException(
                        "Branch " + branchId + " does not match selected branch " + selectedBranch);
            }
        }

        Long effectiveBranch = branchId != null ? branchId : selectedBranch;
        List<DepreciationScheduleResponse> schedules = calculateDepreciationSchedule(tenantId, companyId, fiscalYearCode, effectiveBranch);

        BigDecimal totalDepreciation = schedules.stream()
                .map(DepreciationScheduleResponse::depreciationAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalDepreciation.signum() <= 0) {
            return new DepreciationRunResponse(fiscalYearCode, BigDecimal.ZERO, null, null, schedules);
        }

        CompanyFiscalYear fiscalYear = resolveFiscalYear(tenantId, companyId, fiscalYearCode);
        if (fiscalYear != null) {
            if (fiscalYear.isLocked()) {
                throw com.erp.platform.common.exception.FiscalYearOperationException.locked(
                        "Cannot post depreciation into locked fiscal year: "
                                + fiscalYear.getCode() + " (" + fiscalYear.getName() + ")");
            }
            LocalDate depCheckDate = fiscalYear.getEndDateAd() != null
                    ? fiscalYear.getEndDateAd()
                    : LocalDate.now(java.time.ZoneId.of("Asia/Kathmandu"));
            if (context != null && context.findCompanyId() != null) {
                context.assertFiscalYearWritable(fiscalYear.getId(), depCheckDate);
            }
        }
        LocalDate voucherDate = (fiscalYear != null && fiscalYear.getEndDateAd() != null)
                ? fiscalYear.getEndDateAd()
                : LocalDate.now();
        String periodKey = fiscalYear != null ? fiscalYear.getCode().replaceAll("[^a-zA-Z0-9-]", "") : "FY" + LocalDate.now().getYear();

        // 1. Resolve Accounts:
        // Dr. 5030 Depreciation Expense
        // Cr. 1290 Accumulated Depreciation
        Account depreciationExpense = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "5030")
                .orElseGet(() -> {
                    AccountGroup expGroup = groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "6000")
                            .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "5000"))
                            .orElse(null);
                    Account acc = Account.create(
                            tenantId, companyId, expGroup, "5030",
                            "Depreciation Expense", "ह्रासकट्टी खर्च",
                            AccountClassification.DEPRECIATION_EXPENSE, false, false, "NPR", true
                    );
                    return accountRepository.save(acc);
                });

        Account accumulatedDepreciation = accountRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1290")
                .orElseGet(() -> {
                    AccountGroup assetGroup = groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1100")
                            .or(() -> groupRepository.findByTenantIdAndCompanyIdAndCode(tenantId, companyId, "1000"))
                            .orElse(null);
                    Account acc = Account.create(
                            tenantId, companyId, assetGroup, "1290",
                            "Accumulated Depreciation", "संचित ह्रासकट्टी",
                            AccountClassification.ACCUMULATED_DEPRECIATION, false, false, "NPR", true
                    );
                    return accountRepository.save(acc);
                });

        String voucherNumber = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, "DEP-" + periodKey + "-");

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNumber,
                JournalVoucherType.JOURNAL, voucherDate,
                fiscalYear != null ? fiscalYear.getId() : null, branchId,
                "Nepal Tax Schedule 2 Depreciation for FY " + fiscalYearCode + " (Blocks A-E)",
                "FIXED_ASSETS", fiscalYearCode
        );

        int lineNo = 1;
        // Debit Depreciation Expense
        voucher.addLine(JournalVoucherLine.ofDebit(
                lineNo++, depreciationExpense, totalDepreciation,
                SubledgerType.NONE, null, null,
                "Schedule 2 Diminishing Balance Depreciation for FY " + fiscalYearCode, fiscalYearCode
        ));

        // Credit Accumulated Depreciation
        voucher.addLine(JournalVoucherLine.ofCredit(
                lineNo++, accumulatedDepreciation, totalDepreciation,
                SubledgerType.NONE, null, null,
                "Accumulated depreciation allowance for FY " + fiscalYearCode, fiscalYearCode
        ));

        voucher.post("fixed-assets-depreciation-engine");
        JournalVoucher savedVoucher = voucherRepository.save(voucher);

        // Apply depreciation across active assets
        List<FixedAsset> activeAssets = assetRepository.findByTenantIdAndCompanyIdAndStatus(tenantId, companyId, FixedAssetStatus.ACTIVE);
        for (DepreciationScheduleResponse s : schedules) {
            BigDecimal poolDep = s.depreciationAmount();
            if (poolDep.signum() <= 0) continue;

            List<FixedAsset> poolAssets = activeAssets.stream()
                    .filter(a -> a.getDepreciationPool() == s.pool() && a.getCurrentWdv().signum() > 0)
                    .toList();

            BigDecimal poolWdvSum = poolAssets.stream()
                    .map(FixedAsset::getCurrentWdv)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (poolWdvSum.signum() > 0) {
                for (FixedAsset a : poolAssets) {
                    BigDecimal assetShare = a.getCurrentWdv().divide(poolWdvSum, 6, RoundingMode.HALF_UP);
                    BigDecimal assetDep = poolDep.multiply(assetShare).setScale(4, RoundingMode.HALF_UP);
                    a.applyDepreciation(assetDep);
                    assetRepository.save(a);
                }
            }
        }

        log.info("Auto-posted Schedule 2 Depreciation Voucher {} for FY {} total amount {}",
                voucherNumber, fiscalYearCode, totalDepreciation);

        return new DepreciationRunResponse(
                fiscalYearCode,
                totalDepreciation.setScale(2, RoundingMode.HALF_UP),
                savedVoucher.getVoucherNumber(),
                savedVoucher.getId(),
                schedules
        );
    }

    private BigDecimal computeAdmissibleFactor(LocalDate purchaseDate) {
        if (purchaseDate == null) return FACTOR_ONE;
        try {
            NepaliDate bs = NepaliDateConverter.fromAd(purchaseDate);
            int bsMonth = bs.month(); // 1 = Baisakh, 4 = Shrawan, 9 = Poush, 10 = Magh, 12 = Chaitra
            if (bsMonth >= 4 && bsMonth <= 9) {
                // Shrawan to Poush: 3/3 = 100%
                return FACTOR_ONE;
            } else if (bsMonth >= 10 && bsMonth <= 12) {
                // Magh to Chaitra: 2/3 = 66.67%
                return FACTOR_TWO_THIRDS;
            } else {
                // Baisakh to Ashadh: 1/3 = 33.33%
                return FACTOR_ONE_THIRD;
            }
        } catch (Exception ex) {
            log.debug("Could not compute Bikram Sambat month for date {}: {}", purchaseDate, ex.getMessage());
            return FACTOR_ONE;
        }
    }

    private CompanyFiscalYear resolveFiscalYear(Long tenantId, Long companyId, String fiscalYearCode) {
        if (fiscalYearRepository == null) return null;
        try {
            List<CompanyFiscalYear> list = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
            if (fiscalYearCode != null && !fiscalYearCode.isBlank()) {
                String cleanCode = fiscalYearCode.trim();
                for (CompanyFiscalYear fy : list) {
                    if (fy.getCode().equalsIgnoreCase(cleanCode)) {
                        return fy;
                    }
                }
            }
            LocalDate today = LocalDate.now();
            for (CompanyFiscalYear fy : list) {
                if (fy.isDateWithinFiscalPeriod(today)) {
                    return fy;
                }
            }
            return list.isEmpty() ? null : list.get(0);
        } catch (Exception ex) {
            log.debug("Could not resolve CompanyFiscalYear: {}", ex.getMessage());
            return null;
        }
    }
}

