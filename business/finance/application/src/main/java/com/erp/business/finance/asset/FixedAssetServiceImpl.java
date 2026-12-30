package com.erp.business.finance.asset;

import com.erp.business.finance.asset.dto.*;
import com.erp.business.finance.domain.*;
import com.erp.business.finance.infrastructure.persistence.AccountGroupRepository;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherRepository;
import com.erp.platform.business.context.BusinessContextAccessor;
import com.erp.platform.common.exception.ConflictException;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.nepali.date.NepaliDate;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.common.tenancy.BranchReadScope;
import com.erp.platform.identity.application.BranchScopeGuard;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.exception.UnauthorizedBranchAccessException;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class FixedAssetServiceImpl implements FixedAssetService {

    private static final ZoneId NEPAL_ZONE = ZoneId.of("Asia/Kathmandu");
    private static final BigDecimal FACTOR_ONE = BigDecimal.ONE;
    private static final BigDecimal FACTOR_TWO_THIRDS = new BigDecimal("2").divide(new BigDecimal("3"), 6, RoundingMode.HALF_UP);
    private static final BigDecimal FACTOR_ONE_THIRD = new BigDecimal("1").divide(new BigDecimal("3"), 6, RoundingMode.HALF_UP);

    private final FixedAssetRepository assetRepository;
    private final AccountRepository accountRepository;
    private final AccountGroupRepository groupRepository;
    private final JournalVoucherRepository voucherRepository;
    private final CompanyFiscalYearRepository fiscalYearRepository;
    private final DocumentNumberService documentNumberService;

    private BranchScopeGuard branchScopeGuard;
    private BusinessContextAccessor context;
    private CompanyRepository companyRepository;
    private FixedAssetDepreciationRunRepository depreciationRunRepository;

    @Autowired(required = false)
    public void setBranchScopeGuard(BranchScopeGuard branchScopeGuard) {
        this.branchScopeGuard = branchScopeGuard;
    }

    @Autowired(required = false)
    public void setContext(BusinessContextAccessor context) {
        this.context = context;
    }

    @Autowired(required = false)
    public void setCompanyRepository(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @Autowired(required = false)
    public void setDepreciationRunRepository(FixedAssetDepreciationRunRepository depreciationRunRepository) {
        this.depreciationRunRepository = depreciationRunRepository;
    }

    @Override
    public FixedAssetResponse createAsset(Long tenantId, Long companyId, CreateFixedAssetRequest request) {
        Long branchId = branchScopeGuard != null
                ? branchScopeGuard.resolveWritableBranch(request.branchId())
                : request.branchId();

        LocalDate lockCheckDate = request.inUseDate() != null ? request.inUseDate() : request.purchaseDate();
        validateBooksLockDate(tenantId, companyId, lockCheckDate,
                "Cannot register fixed asset on or before company books lock date");

        String code = request.assetCode().trim().toUpperCase();
        if (assetRepository.existsByTenantIdAndCompanyIdAndAssetCode(tenantId, companyId, code)) {
            throw new ConflictException("Fixed asset code already exists: " + code);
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
                request.inUseDate(),
                request.originalCost(),
                request.salvageValue(),
                request.usefulLifeYears(),
                request.purchaseSource(),
                request.linkedPurchaseBillId(),
                request.linkedLoanId(),
                request.bookDepreciationMethod(),
                request.bookDepreciationRate(),
                request.assetAccountId(),
                request.accumulatedDepAccountId()
        );

        FixedAsset saved = assetRepository.save(asset);
        return FixedAssetResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public FixedAssetResponse getAssetById(Long tenantId, Long companyId, Long id) {
        FixedAsset asset = loadAuthorizedAsset(tenantId, companyId, id);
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
    public FixedAssetResponse updateAsset(Long tenantId, Long companyId, Long id, UpdateFixedAssetRequest request) {
        FixedAsset asset = loadAuthorizedAsset(tenantId, companyId, id);
        if (asset.getStatus() != FixedAssetStatus.ACTIVE) {
            throw new ConflictException("Cannot edit fixed asset " + asset.getAssetCode()
                    + " because status is " + asset.getStatus());
        }
        if (request.inUseDate() != null && !request.inUseDate().equals(asset.getInUseDate())) {
            validateBooksLockDate(tenantId, companyId, request.inUseDate(),
                    "Cannot set asset in-use date on or before company books lock date");
        }
        asset.updateMetadata(
                request.name(),
                request.description(),
                request.inUseDate(),
                request.bookDepreciationMethod(),
                request.bookDepreciationRate(),
                request.salvageValue(),
                request.usefulLifeYears()
        );
        FixedAsset saved = assetRepository.save(asset);
        return FixedAssetResponse.from(saved);
    }

    @Override
    public FixedAssetResponse disposeAsset(Long tenantId, Long companyId, Long id, DisposeFixedAssetRequest request) {
        FixedAsset asset = loadAuthorizedAsset(tenantId, companyId, id);
        validateBooksLockDate(tenantId, companyId, request.disposalDate(),
                "Cannot dispose fixed asset on or before company books lock date");

        if (asset.getStatus() != FixedAssetStatus.ACTIVE) {
            throw new ConflictException("Fixed asset " + asset.getAssetCode() + " is already " + asset.getStatus());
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
                : LocalDate.of(LocalDate.now(NEPAL_ZONE).getYear(), 7, 16);
        LocalDate fyEndDate = (fiscalYear != null && fiscalYear.getEndDateAd() != null)
                ? fiscalYear.getEndDateAd()
                : LocalDate.of(LocalDate.now(NEPAL_ZONE).getYear() + 1, 7, 15);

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
        CompanyFiscalYear fiscalYear = resolveFiscalYear(tenantId, companyId, fiscalYearCode);
        if (fiscalYear != null) {
            if (fiscalYear.isLocked()) {
                throw FiscalYearOperationException.locked(
                        "Cannot post depreciation into locked fiscal year: "
                                + fiscalYear.getCode() + " (" + fiscalYear.getName() + ")");
            }
            LocalDate depCheckDate = fiscalYear.getEndDateAd() != null
                    ? fiscalYear.getEndDateAd()
                    : LocalDate.now(NEPAL_ZONE);
            if (context != null && context.findCompanyId() != null) {
                context.assertFiscalYearWritable(fiscalYear.getId(), depCheckDate);
            }
        }

        LocalDate voucherDate = (fiscalYear != null && fiscalYear.getEndDateAd() != null)
                ? fiscalYear.getEndDateAd()
                : LocalDate.now(NEPAL_ZONE);
        validateBooksLockDate(tenantId, companyId, voucherDate,
                "Cannot post depreciation on or before company books lock date");

        List<DepreciationScheduleResponse> schedules = calculateDepreciationSchedule(tenantId, companyId, fiscalYearCode, effectiveBranch);

        BigDecimal totalDepreciation = schedules.stream()
                .map(DepreciationScheduleResponse::depreciationAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalDepreciation.signum() <= 0) {
            return new DepreciationRunResponse(fiscalYearCode, BigDecimal.ZERO, null, null, schedules);
        }

        Long resolvedFiscalYearId = (fiscalYear != null && fiscalYear.getId() != null) ? fiscalYear.getId() : 0L;
        String resolvedFyCode = fiscalYear != null ? fiscalYear.getCode() : fiscalYearCode;

        List<FixedAsset> activeAssets = assetRepository.findByTenantIdAndCompanyIdAndStatus(
                tenantId, companyId, FixedAssetStatus.ACTIVE);
        if (effectiveBranch != null) {
            activeAssets = activeAssets.stream()
                    .filter(a -> a.getBranchId() == null || effectiveBranch.equals(a.getBranchId()))
                    .toList();
        }

        List<PlannedDepreciationAllocation> plannedAllocations = planAllocations(schedules, activeAssets);
        if (depreciationRunRepository != null) {
            for (PlannedDepreciationAllocation alloc : plannedAllocations) {
                if (depreciationRunRepository.existsByTenantIdAndCompanyIdAndAssetIdAndFiscalYearIdAndStatus(
                        tenantId, companyId, alloc.asset().getId(), resolvedFiscalYearId, DepreciationRunStatus.POSTED)) {
                    throw new ConflictException("Depreciation already posted for asset "
                            + alloc.asset().getAssetCode() + " in fiscal year "
                            + (resolvedFyCode != null ? resolvedFyCode : resolvedFiscalYearId));
                }
            }
        }

        String periodKey = resolvedFyCode != null
                ? resolvedFyCode.replaceAll("[^a-zA-Z0-9-]", "")
                : "FY" + LocalDate.now(NEPAL_ZONE).getYear();

        DepreciationAccounts accounts = resolveOrCreateDepreciationAccounts(tenantId, companyId);
        String voucherNumber = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, "DEP-" + periodKey + "-");

        JournalVoucher voucher = JournalVoucher.createDraft(
                tenantId, companyId, voucherNumber,
                JournalVoucherType.JOURNAL, voucherDate,
                fiscalYear != null ? fiscalYear.getId() : null, effectiveBranch,
                "Nepal Tax Schedule 2 Depreciation for FY " + resolvedFyCode + " (Blocks A-E)",
                "FIXED_ASSETS", resolvedFyCode
        );

        int lineNo = 1;
        voucher.addLine(JournalVoucherLine.ofDebit(
                lineNo++, accounts.depreciationExpense(), totalDepreciation,
                SubledgerType.NONE, null, null,
                "Schedule 2 Diminishing Balance Depreciation for FY " + resolvedFyCode, resolvedFyCode
        ));
        voucher.addLine(JournalVoucherLine.ofCredit(
                lineNo, accounts.accumulatedDepreciation(), totalDepreciation,
                SubledgerType.NONE, null, null,
                "Accumulated depreciation allowance for FY " + resolvedFyCode, resolvedFyCode
        ));

        String actor = resolveActor();
        voucher.post(actor);
        JournalVoucher savedVoucher = voucherRepository.save(voucher);

        for (PlannedDepreciationAllocation alloc : plannedAllocations) {
            FixedAsset a = alloc.asset();
            BigDecimal openingWdv = a.getCurrentWdv() != null ? a.getCurrentWdv() : BigDecimal.ZERO;
            a.applyDepreciation(alloc.amount());
            assetRepository.save(a);

            if (depreciationRunRepository != null) {
                FixedAssetDepreciationRun run = FixedAssetDepreciationRun.create(
                        tenantId,
                        companyId,
                        a.getBranchId() != null ? a.getBranchId() : effectiveBranch,
                        resolvedFiscalYearId,
                        resolvedFyCode,
                        a.getId(),
                        voucherDate,
                        alloc.amount(),
                        openingWdv,
                        a.getCurrentWdv(),
                        savedVoucher.getId(),
                        savedVoucher.getVoucherNumber(),
                        actor
                );
                depreciationRunRepository.save(run);
            }
        }

        log.info("Auto-posted Schedule 2 Depreciation Voucher {} for FY {} total amount {}",
                voucherNumber, resolvedFyCode, totalDepreciation);

        return new DepreciationRunResponse(
                resolvedFyCode,
                totalDepreciation.setScale(2, RoundingMode.HALF_UP),
                savedVoucher.getVoucherNumber(),
                savedVoucher.getId(),
                schedules
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<DepreciationRunItemResponse> listDepreciationRuns(Long tenantId, Long companyId) {
        if (depreciationRunRepository == null) {
            return List.of();
        }
        Long effectiveBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(null, true)
                : BranchReadScope.resolveReadBranchId();

        Map<Long, FixedAsset> assetsById = assetRepository.findByTenantIdAndCompanyId(tenantId, companyId)
                .stream()
                .collect(Collectors.toMap(FixedAsset::getId, Function.identity(), (a, b) -> a));

        return depreciationRunRepository.findByTenantIdAndCompanyIdOrderByPeriodEndDateDescIdDesc(tenantId, companyId)
                .stream()
                .filter(run -> effectiveBranch == null || run.getBranchId() == null || effectiveBranch.equals(run.getBranchId()))
                .map(run -> toRunItemResponse(run, assetsById.get(run.getAssetId())))
                .toList();
    }

    @Override
    public DepreciationRunItemResponse undoDepreciationRun(Long tenantId, Long companyId, Long runId) {
        if (depreciationRunRepository == null) {
            throw new ResourceNotFoundException("Depreciation run repository unavailable");
        }
        FixedAssetDepreciationRun run = depreciationRunRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, runId)
                .orElseThrow(() -> new ResourceNotFoundException("Depreciation run not found: " + runId));

        assertBranchAuthorized(run.getBranchId(), "Depreciation run " + runId);

        if (run.getStatus() == DepreciationRunStatus.REVERSED) {
            throw new ConflictException("Depreciation run " + runId + " has already been reversed");
        }

        validateBooksLockDate(tenantId, companyId, run.getPeriodEndDate(),
                "Cannot undo depreciation on or before company books lock date");

        FixedAsset asset = loadAuthorizedAsset(tenantId, companyId, run.getAssetId());
        asset.reverseDepreciation(run.getDepreciationAmount());
        assetRepository.save(asset);

        DepreciationAccounts accounts = resolveOrCreateDepreciationAccounts(tenantId, companyId);
        String fyLabel = run.getFiscalYearCode() != null ? run.getFiscalYearCode() : String.valueOf(run.getFiscalYearId());
        String periodKey = fyLabel.replaceAll("[^a-zA-Z0-9-]", "");
        String revNumber = documentNumberService.nextNumber(
                tenantId, companyId, "JOURNAL_VOUCHER", periodKey, "DEPREV-" + periodKey + "-");

        JournalVoucher reversal = JournalVoucher.createDraft(
                tenantId, companyId, revNumber,
                JournalVoucherType.JOURNAL, LocalDate.now(NEPAL_ZONE),
                run.getFiscalYearId() != null && run.getFiscalYearId() > 0 ? run.getFiscalYearId() : null,
                run.getBranchId(),
                "Reversal of depreciation run #" + run.getId() + " for asset " + asset.getAssetCode(),
                "FIXED_ASSETS", String.valueOf(run.getId())
        );

        BigDecimal amt = run.getDepreciationAmount().setScale(2, RoundingMode.HALF_UP);
        reversal.addLine(JournalVoucherLine.ofDebit(
                1, accounts.accumulatedDepreciation(), amt,
                SubledgerType.NONE, null, null,
                "Reverse accumulated depreciation for " + asset.getAssetCode(), asset.getAssetCode()
        ));
        reversal.addLine(JournalVoucherLine.ofCredit(
                2, accounts.depreciationExpense(), amt,
                SubledgerType.NONE, null, null,
                "Reverse depreciation expense for " + asset.getAssetCode(), asset.getAssetCode()
        ));

        String actor = resolveActor();
        reversal.post(actor);
        JournalVoucher savedReversal = voucherRepository.save(reversal);

        run.markReversed(savedReversal.getId(), actor);
        FixedAssetDepreciationRun savedRun = depreciationRunRepository.save(run);
        return toRunItemResponse(savedRun, asset);
    }

    @Override
    @Transactional(readOnly = true)
    public Annex5ScheduleResponse calculateAnnex5Schedule(Long tenantId, Long companyId, Long fiscalYearId, Long branchId) {
        Long effectiveBranch = branchScopeGuard != null
                ? branchScopeGuard.resolveAuthorizedReadBranch(branchId, true)
                : (branchId != null ? branchId : BranchReadScope.resolveReadBranchId());

        CompanyFiscalYear fiscalYear = resolveFiscalYearByIdOrActive(tenantId, companyId, fiscalYearId);
        LocalDate fyStartDate = (fiscalYear != null && fiscalYear.getStartDateAd() != null)
                ? fiscalYear.getStartDateAd()
                : LocalDate.of(LocalDate.now(NEPAL_ZONE).getYear(), 7, 16);
        LocalDate fyEndDate = (fiscalYear != null && fiscalYear.getEndDateAd() != null)
                ? fiscalYear.getEndDateAd()
                : LocalDate.of(LocalDate.now(NEPAL_ZONE).getYear() + 1, 7, 15);

        Company company = companyRepository != null
                ? companyRepository.findByTenantIdAndId(tenantId, companyId).orElse(null)
                : null;
        String companyName = company != null ? company.getCompanyName() : null;
        String companyPan = company != null ? company.getPanNumber() : null;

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

        List<Annex5PoolRowResponse> poolRows = new ArrayList<>();
        BigDecimal totalOpeningWdv = BigDecimal.ZERO;
        BigDecimal totalAdditionsGross = BigDecimal.ZERO;
        BigDecimal totalAbsorbed = BigDecimal.ZERO;
        BigDecimal totalUnabsorbed = BigDecimal.ZERO;
        BigDecimal totalDisposals = BigDecimal.ZERO;
        BigDecimal totalBase = BigDecimal.ZERO;
        BigDecimal totalEligibleDep = BigDecimal.ZERO;
        BigDecimal totalClosingWdv = BigDecimal.ZERO;

        for (DepreciationPool pool : DepreciationPool.values()) {
            List<FixedAsset> poolAssets = allAssets.stream()
                    .filter(a -> a.getDepreciationPool() == pool)
                    .toList();

            BigDecimal openingWdv = BigDecimal.ZERO;
            BigDecimal addFull = BigDecimal.ZERO;
            BigDecimal addTwoThirds = BigDecimal.ZERO;
            BigDecimal addOneThird = BigDecimal.ZERO;
            BigDecimal absorbed = BigDecimal.ZERO;
            BigDecimal unabsorbed = BigDecimal.ZERO;
            BigDecimal disposals = BigDecimal.ZERO;

            for (FixedAsset asset : poolAssets) {
                LocalDate effectiveDate = asset.getInUseDate() != null ? asset.getInUseDate() : asset.getPurchaseDate();
                boolean isAddition = effectiveDate != null
                        && !effectiveDate.isBefore(fyStartDate)
                        && !effectiveDate.isAfter(fyEndDate);

                if (effectiveDate != null && effectiveDate.isAfter(fyEndDate)) {
                    continue;
                }

                if (!isAddition) {
                    boolean disposedBeforeYear = asset.getStatus() == FixedAssetStatus.DISPOSED
                            && asset.getDisposalDate() != null
                            && asset.getDisposalDate().isBefore(fyStartDate);
                    if (!disposedBeforeYear) {
                        BigDecimal openVal = asset.getOpeningWdv() != null ? asset.getOpeningWdv() : BigDecimal.ZERO;
                        openingWdv = openingWdv.add(openVal);
                    }
                } else {
                    BigDecimal cost = asset.getOriginalCost() != null ? asset.getOriginalCost() : BigDecimal.ZERO;
                    int bsMonth = NepaliDateConverter.fromAd(effectiveDate).month();
                    BigDecimal absorbedPart;
                    if (bsMonth >= 4 && bsMonth <= 9) {
                        addFull = addFull.add(cost);
                        absorbedPart = cost.setScale(4, RoundingMode.HALF_UP);
                    } else if (bsMonth >= 10 && bsMonth <= 12) {
                        addTwoThirds = addTwoThirds.add(cost);
                        absorbedPart = cost.multiply(BigDecimal.valueOf(2))
                                .divide(BigDecimal.valueOf(3), 4, RoundingMode.HALF_UP);
                    } else {
                        addOneThird = addOneThird.add(cost);
                        absorbedPart = cost.divide(BigDecimal.valueOf(3), 4, RoundingMode.HALF_UP);
                    }
                    BigDecimal unabsorbedPart = cost.subtract(absorbedPart);
                    absorbed = absorbed.add(absorbedPart);
                    unabsorbed = unabsorbed.add(unabsorbedPart);
                }

                if (asset.getStatus() == FixedAssetStatus.DISPOSED && asset.getDisposalDate() != null
                        && !asset.getDisposalDate().isBefore(fyStartDate)
                        && !asset.getDisposalDate().isAfter(fyEndDate)) {
                    BigDecimal proceeds = asset.getDisposalProceeds() != null
                            ? asset.getDisposalProceeds()
                            : BigDecimal.ZERO;
                    disposals = disposals.add(proceeds);
                }
            }

            BigDecimal additionsGross = addFull.add(addTwoThirds).add(addOneThird);
            BigDecimal depBase = openingWdv.add(absorbed).subtract(disposals);
            if (depBase.compareTo(BigDecimal.ZERO) < 0) {
                depBase = BigDecimal.ZERO;
            }

            BigDecimal rate = pool.getDefaultRate();
            BigDecimal eligibleDep = BigDecimal.ZERO;
            if (pool.isDiminishingBalance()) {
                eligibleDep = depBase.multiply(rate).setScale(4, RoundingMode.HALF_UP);
            } else {
                for (FixedAsset asset : poolAssets) {
                    if (asset.getStatus() == FixedAssetStatus.ACTIVE
                            && asset.getUsefulLifeYears() != null
                            && asset.getUsefulLifeYears() > 0) {
                        BigDecimal annualDep = asset.getOriginalCost()
                                .divide(BigDecimal.valueOf(asset.getUsefulLifeYears()), 4, RoundingMode.HALF_UP);
                        eligibleDep = eligibleDep.add(annualDep);
                    }
                }
                if (eligibleDep.compareTo(depBase) > 0) {
                    eligibleDep = depBase;
                }
            }

            BigDecimal closingWdv = depBase.subtract(eligibleDep).add(unabsorbed);
            if (closingWdv.compareTo(BigDecimal.ZERO) < 0) {
                closingWdv = BigDecimal.ZERO;
            }

            BigDecimal ratePercent = rate.multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowOpen = openingWdv.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowGross = additionsGross.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowFull = addFull.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowTwoThirds = addTwoThirds.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowOneThird = addOneThird.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowAbsorbed = absorbed.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowUnabsorbed = unabsorbed.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowDisposals = disposals.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowBase = depBase.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowEligibleDep = eligibleDep.setScale(2, RoundingMode.HALF_UP);
            BigDecimal rowClosing = closingWdv.setScale(2, RoundingMode.HALF_UP);

            poolRows.add(new Annex5PoolRowResponse(
                    pool,
                    pool.getDescription(),
                    ratePercent,
                    rowOpen,
                    rowGross,
                    rowFull,
                    rowTwoThirds,
                    rowOneThird,
                    rowAbsorbed,
                    rowUnabsorbed,
                    rowDisposals,
                    rowBase,
                    rowEligibleDep,
                    rowClosing,
                    poolAssets.size()
            ));

            totalOpeningWdv = totalOpeningWdv.add(rowOpen);
            totalAdditionsGross = totalAdditionsGross.add(rowGross);
            totalAbsorbed = totalAbsorbed.add(rowAbsorbed);
            totalUnabsorbed = totalUnabsorbed.add(rowUnabsorbed);
            totalDisposals = totalDisposals.add(rowDisposals);
            totalBase = totalBase.add(rowBase);
            totalEligibleDep = totalEligibleDep.add(rowEligibleDep);
            totalClosingWdv = totalClosingWdv.add(rowClosing);
        }

        return new Annex5ScheduleResponse(
                companyName,
                companyPan,
                fiscalYear != null ? fiscalYear.getId() : fiscalYearId,
                fiscalYear != null ? fiscalYear.getCode() : null,
                fyStartDate,
                fyEndDate,
                poolRows,
                totalOpeningWdv,
                totalAdditionsGross,
                totalAbsorbed,
                totalUnabsorbed,
                totalDisposals,
                totalBase,
                totalEligibleDep,
                totalClosingWdv
        );
    }

    private CompanyFiscalYear resolveFiscalYearByIdOrActive(Long tenantId, Long companyId, Long fiscalYearId) {
        if (fiscalYearRepository == null) {
            return null;
        }
        if (fiscalYearId != null) {
            return fiscalYearRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, fiscalYearId)
                    .orElseThrow(() -> new ResourceNotFoundException("Fiscal year not found: " + fiscalYearId));
        }
        return resolveFiscalYear(tenantId, companyId, null);
    }

    private FixedAsset loadAuthorizedAsset(Long tenantId, Long companyId, Long id) {
        FixedAsset asset = assetRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, id)
                .orElseThrow(() -> new ResourceNotFoundException("Fixed asset not found: " + id));
        assertBranchAuthorized(asset.getBranchId(), "Fixed asset " + id);
        return asset;
    }

    private void assertBranchAuthorized(Long entityBranchId, String label) {
        Long selectedBranch = BranchReadScope.resolveReadBranchId();
        if (selectedBranch != null && entityBranchId != null && !selectedBranch.equals(entityBranchId)) {
            throw new UnauthorizedBranchAccessException(label + " does not belong to branch " + selectedBranch);
        }
        if (branchScopeGuard != null && entityBranchId != null) {
            branchScopeGuard.assertBranchAccess(entityBranchId);
        }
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

    private List<PlannedDepreciationAllocation> planAllocations(
            List<DepreciationScheduleResponse> schedules, List<FixedAsset> activeAssets) {
        List<PlannedDepreciationAllocation> allocations = new ArrayList<>();
        for (DepreciationScheduleResponse s : schedules) {
            BigDecimal poolDep = s.depreciationAmount();
            if (poolDep == null || poolDep.signum() <= 0) {
                continue;
            }
            List<FixedAsset> poolAssets = activeAssets.stream()
                    .filter(a -> a.getDepreciationPool() == s.pool()
                            && a.getCurrentWdv() != null && a.getCurrentWdv().signum() > 0)
                    .toList();

            BigDecimal poolWdvSum = poolAssets.stream()
                    .map(FixedAsset::getCurrentWdv)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            if (poolWdvSum.signum() > 0) {
                for (FixedAsset a : poolAssets) {
                    BigDecimal assetShare = a.getCurrentWdv().divide(poolWdvSum, 6, RoundingMode.HALF_UP);
                    BigDecimal assetDep = poolDep.multiply(assetShare).setScale(4, RoundingMode.HALF_UP);
                    if (assetDep.signum() > 0) {
                        allocations.add(new PlannedDepreciationAllocation(a, assetDep));
                    }
                }
            }
        }
        return allocations;
    }

    private DepreciationAccounts resolveOrCreateDepreciationAccounts(Long tenantId, Long companyId) {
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

        return new DepreciationAccounts(depreciationExpense, accumulatedDepreciation);
    }

    private DepreciationRunItemResponse toRunItemResponse(FixedAssetDepreciationRun run, FixedAsset asset) {
        return new DepreciationRunItemResponse(
                run.getId(),
                run.getFiscalYearId(),
                run.getFiscalYearCode(),
                run.getAssetId(),
                asset != null ? asset.getAssetCode() : null,
                asset != null ? asset.getName() : null,
                run.getPeriodEndDate(),
                run.getDepreciationAmount(),
                run.getOpeningWdv(),
                run.getClosingWdv(),
                run.getVoucherId(),
                run.getVoucherNumber(),
                run.getReversalVoucherId(),
                run.getStatus()
        );
    }

    private String resolveActor() {
        if (context != null) {
            try {
                String uid = context.getUserId();
                if (uid != null && !uid.isBlank()) {
                    return uid;
                }
            } catch (Exception ignored) {
            }
        }
        return "fixed-assets-depreciation-engine";
    }

    private BigDecimal computeAdmissibleFactor(LocalDate purchaseDate) {
        if (purchaseDate == null) return FACTOR_ONE;
        NepaliDate bs = NepaliDateConverter.fromAd(purchaseDate);
        int bsMonth = bs.month();
        if (bsMonth >= 4 && bsMonth <= 9) {
            return FACTOR_ONE;
        } else if (bsMonth >= 10 && bsMonth <= 12) {
            return FACTOR_TWO_THIRDS;
        } else {
            return FACTOR_ONE_THIRD;
        }
    }

    private CompanyFiscalYear resolveFiscalYear(Long tenantId, Long companyId, String fiscalYearCode) {
        if (fiscalYearRepository == null) return null;
        List<CompanyFiscalYear> list = fiscalYearRepository.findByTenantIdAndCompanyIdOrderByStartDateDesc(tenantId, companyId);
        if (fiscalYearCode != null && !fiscalYearCode.isBlank()) {
            String cleanCode = fiscalYearCode.trim();
            for (CompanyFiscalYear fy : list) {
                if (fy.getCode().equalsIgnoreCase(cleanCode)) {
                    return fy;
                }
            }
        }
        LocalDate today = LocalDate.now(NEPAL_ZONE);
        for (CompanyFiscalYear fy : list) {
            if (fy.isDateWithinFiscalPeriod(today)) {
                return fy;
            }
        }
        return list.isEmpty() ? null : list.get(0);
    }

    private record PlannedDepreciationAllocation(FixedAsset asset, BigDecimal amount) {}

    private record DepreciationAccounts(Account depreciationExpense, Account accumulatedDepreciation) {}
}
