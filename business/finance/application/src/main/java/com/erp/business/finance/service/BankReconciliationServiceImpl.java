package com.erp.business.finance.service;

import com.erp.business.finance.domain.Account;
import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.dto.BankReconciliationLineResponse;
import com.erp.business.finance.dto.BankReconciliationStatementResponse;
import com.erp.business.finance.dto.BatchReconcileRequest;
import com.erp.business.finance.dto.ReconcileLineRequest;
import com.erp.business.finance.infrastructure.persistence.AccountRepository;
import com.erp.business.finance.infrastructure.persistence.JournalVoucherLineRepository;
import com.erp.business.finance.shared.security.FinancePermissions;
import com.erp.platform.common.exception.ResourceNotFoundException;
import com.erp.platform.common.exception.ValidationException;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.security.annotation.RequiresPermission;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class BankReconciliationServiceImpl implements BankReconciliationService {

    private final AccountRepository accountRepository;
    private final JournalVoucherLineRepository voucherLineRepository;

    private static final int MONEY_SCALE = 4;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

    @Override
    @Transactional(readOnly = true)
    @RequiresPermission(FinancePermissions.FINANCE_VIEW)
    public BankReconciliationStatementResponse getStatement(
            Long tenantId, Long companyId, Long accountId, LocalDate asOfDate, Boolean reconciledFilter) {

        Account account = loadAccount(tenantId, companyId, accountId);
        if (!Boolean.TRUE.equals(account.getIsBankOrCash())) {
            throw new ValidationException(String.format(
                    "Account '%s' (%s) is not marked as a Bank or Cash account. (बैंक वा नगद खाता हुनुपर्छ)",
                    account.getName(), account.getCode()));
        }

        LocalDate targetDate = asOfDate != null ? asOfDate : LocalDate.now();
        String asOfDateNp = NepaliDateConverter.format(targetDate);

        List<JournalVoucherLine> allLines = voucherLineRepository.findLinesForReconciliation(
                tenantId, companyId, accountId, targetDate);

        BigDecimal opening = account.getOpeningBalance() != null ? account.getOpeningBalance() : ZERO;
        BigDecimal totalDebit = ZERO;
        BigDecimal totalCredit = ZERO;

        BigDecimal totalUnclearedDeposits = ZERO;
        BigDecimal totalUnclearedCheques = ZERO;
        int unclearedDepositsCount = 0;
        int unclearedChequesCount = 0;
        int reconciledCount = 0;

        List<BankReconciliationLineResponse> lineResponses = new ArrayList<>();

        for (JournalVoucherLine line : allLines) {
            BigDecimal dr = line.getDebitAmount() != null ? line.getDebitAmount() : ZERO;
            BigDecimal cr = line.getCreditAmount() != null ? line.getCreditAmount() : ZERO;

            totalDebit = totalDebit.add(dr);
            totalCredit = totalCredit.add(cr);

            boolean isRec = Boolean.TRUE.equals(line.getIsReconciled());

            if (isRec) {
                reconciledCount++;
            } else {
                if (dr.signum() > 0) {
                    totalUnclearedDeposits = totalUnclearedDeposits.add(dr);
                    unclearedDepositsCount++;
                }
                if (cr.signum() > 0) {
                    totalUnclearedCheques = totalUnclearedCheques.add(cr);
                    unclearedChequesCount++;
                }
            }

            // Filter for display
            if (reconciledFilter != null && isRec != reconciledFilter) {
                continue;
            }

            lineResponses.add(new BankReconciliationLineResponse(
                    line.getId(),
                    line.getJournalVoucher().getId(),
                    line.getJournalVoucher().getVoucherNumber(),
                    line.getJournalVoucher().getVoucherDate(),
                    line.getJournalVoucher().getVoucherDateNp(),
                    line.getNarration(),
                    line.getReferenceNo(),
                    dr,
                    cr,
                    isRec,
                    line.getClearedAt(),
                    line.getBankReference(),
                    line.getReconciledBy(),
                    line.getReconciledAt()
            ));
        }

        // Standard Asset balance: Opening + Debit - Credit
        BigDecimal glBookBalance = opening.add(totalDebit).subtract(totalCredit).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        // Expected Bank Balance = GL Balance - Uncleared Deposits + Uncleared Cheques
        BigDecimal expectedBankBalance = glBookBalance
                .subtract(totalUnclearedDeposits)
                .add(totalUnclearedCheques)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new BankReconciliationStatementResponse(
                account.getId(),
                account.getCode(),
                account.getName(),
                account.getCurrency(),
                targetDate,
                asOfDateNp,
                glBookBalance,
                totalUnclearedDeposits.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                totalUnclearedCheques.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                expectedBankBalance,
                unclearedDepositsCount,
                unclearedChequesCount,
                reconciledCount,
                lineResponses
        );
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public BankReconciliationLineResponse reconcileLine(
            Long tenantId, Long companyId, ReconcileLineRequest request, String actor) {
        JournalVoucherLine line = loadLine(tenantId, companyId, request.lineId());
        line.markReconciled(request.clearedDate(), request.bankReference(), actor);
        JournalVoucherLine saved = voucherLineRepository.save(line);
        return toLineResponse(saved);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public BankReconciliationLineResponse unreconcileLine(
            Long tenantId, Long companyId, Long lineId, String actor) {
        JournalVoucherLine line = loadLine(tenantId, companyId, lineId);
        line.unmarkReconciled();
        JournalVoucherLine saved = voucherLineRepository.save(line);
        return toLineResponse(saved);
    }

    @Override
    @Transactional
    @RequiresPermission(FinancePermissions.FINANCE_UPDATE)
    public List<BankReconciliationLineResponse> batchReconcile(
            Long tenantId, Long companyId, BatchReconcileRequest request, String actor) {
        List<BankReconciliationLineResponse> responses = new ArrayList<>();
        for (ReconcileLineRequest lineReq : request.lines()) {
            JournalVoucherLine line = loadLine(tenantId, companyId, lineReq.lineId());
            line.markReconciled(lineReq.clearedDate(), lineReq.bankReference(), actor);
            responses.add(toLineResponse(voucherLineRepository.save(line)));
        }
        return responses;
    }

    private Account loadAccount(Long tenantId, Long companyId, Long accountId) {
        return accountRepository.findByTenantIdAndCompanyIdAndId(tenantId, companyId, accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account " + accountId + " not found"));
    }

    private JournalVoucherLine loadLine(Long tenantId, Long companyId, Long lineId) {
        JournalVoucherLine line = voucherLineRepository.findById(lineId)
                .orElseThrow(() -> new ResourceNotFoundException("Journal voucher line " + lineId + " not found"));
        if (!line.getTenantId().equals(tenantId) || !line.getCompanyId().equals(companyId)) {
            throw new ResourceNotFoundException("Journal voucher line " + lineId + " not found in this company");
        }
        return line;
    }

    private BankReconciliationLineResponse toLineResponse(JournalVoucherLine line) {
        return new BankReconciliationLineResponse(
                line.getId(),
                line.getJournalVoucher().getId(),
                line.getJournalVoucher().getVoucherNumber(),
                line.getJournalVoucher().getVoucherDate(),
                line.getJournalVoucher().getVoucherDateNp(),
                line.getNarration(),
                line.getReferenceNo(),
                line.getDebitAmount(),
                line.getCreditAmount(),
                Boolean.TRUE.equals(line.getIsReconciled()),
                line.getClearedAt(),
                line.getBankReference(),
                line.getReconciledBy(),
                line.getReconciledAt()
        );
    }
}

