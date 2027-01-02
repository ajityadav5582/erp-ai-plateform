package com.erp.business.finance.infrastructure.persistence;

import com.erp.business.finance.domain.JournalVoucherLine;
import com.erp.business.finance.domain.SubledgerType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface JournalVoucherLineRepository extends JpaRepository<JournalVoucherLine, Long> {

    List<JournalVoucherLine> findByTenantIdAndCompanyIdAndJournalVoucherIdOrderByLineNumberAsc(
            Long tenantId, Long companyId, Long voucherId);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.account.id = :accountId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        ORDER BY v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findLedgerLines(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.account.id = :accountId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        ORDER BY v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findLedgerLinesForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    default List<JournalVoucherLine> findLedgerLines(
            Long tenantId, Long companyId, Long accountId, LocalDate fromDate, LocalDate toDate) {
        return findLedgerLines(tenantId, companyId, accountId, null, fromDate, toDate);
    }

    @Query("""
        SELECT COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.account.id = :accountId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate < :beforeDate
    """)
    List<Object[]> sumTotalsBeforeDate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("beforeDate") LocalDate beforeDate);

    @Query("""
        SELECT COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.account.id = :accountId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate < :beforeDate
    """)
    List<Object[]> sumTotalsBeforeDateForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("beforeDate") LocalDate beforeDate);

    default List<Object[]> sumTotalsBeforeDate(
            Long tenantId, Long companyId, Long accountId, LocalDate beforeDate) {
        return sumTotalsBeforeDate(tenantId, companyId, accountId, null, beforeDate);
    }

    @Query("""
        SELECT l.account.id, COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        GROUP BY l.account.id
    """)
    List<Object[]> sumTotalsByAccount(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    default List<Object[]> sumTotalsByAccount(
            Long tenantId, Long companyId, LocalDate fromDate, LocalDate toDate) {
        return sumTotalsByAccount(tenantId, companyId, null, fromDate, toDate);
    }

    @Query("""
        SELECT l.account.id, COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        GROUP BY l.account.id
    """)
    List<Object[]> sumTotalsByAccountForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT l.account.id, COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND v.fiscalYearId = :fiscalYearId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        GROUP BY l.account.id
    """)
    List<Object[]> sumTotalsByAccountForFiscalYear(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT l.account.id, COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND v.fiscalYearId = :fiscalYearId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        GROUP BY l.account.id
    """)
    List<Object[]> sumTotalsByAccountForFiscalYearAndHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.account.id = :accountId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate <= :asOfDate
        ORDER BY v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findLinesForReconciliation(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("asOfDate") LocalDate asOfDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.account.id = :accountId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate <= :asOfDate
        ORDER BY v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findLinesForReconciliationForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("asOfDate") LocalDate asOfDate);

    default List<JournalVoucherLine> findLinesForReconciliation(
            Long tenantId, Long companyId, Long accountId, LocalDate asOfDate) {
        return findLinesForReconciliation(tenantId, companyId, accountId, null, asOfDate);
    }

    @Query("""
        SELECT COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.subledgerType = :subledgerType
          AND l.subledgerId = :subledgerId
          AND (:accountId IS NULL OR l.account.id = :accountId)
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate < :beforeDate
    """)
    List<Object[]> sumSubledgerTotalsBeforeDate(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("subledgerType") SubledgerType subledgerType,
            @Param("subledgerId") Long subledgerId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("beforeDate") LocalDate beforeDate);

    @Query("""
        SELECT COALESCE(SUM(l.debitAmount), 0), COALESCE(SUM(l.creditAmount), 0)
        FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.subledgerType = :subledgerType
          AND l.subledgerId = :subledgerId
          AND (:accountId IS NULL OR l.account.id = :accountId)
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate < :beforeDate
    """)
    List<Object[]> sumSubledgerTotalsBeforeDateForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("subledgerType") SubledgerType subledgerType,
            @Param("subledgerId") Long subledgerId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("beforeDate") LocalDate beforeDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.subledgerType = :subledgerType
          AND l.subledgerId = :subledgerId
          AND (:accountId IS NULL OR l.account.id = :accountId)
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        ORDER BY v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findSubledgerLines(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("subledgerType") SubledgerType subledgerType,
            @Param("subledgerId") Long subledgerId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.subledgerType = :subledgerType
          AND l.subledgerId = :subledgerId
          AND (:accountId IS NULL OR l.account.id = :accountId)
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
        ORDER BY v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findSubledgerLinesForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("subledgerType") SubledgerType subledgerType,
            @Param("subledgerId") Long subledgerId,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.subledgerType = :subledgerType
          AND l.subledgerId IS NOT NULL
          AND (:accountId IS NULL OR l.account.id = :accountId)
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND v.status = 'POSTED'
          AND v.voucherDate <= :asOfDate
        ORDER BY l.subledgerId ASC, v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findLinesForAging(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("subledgerType") SubledgerType subledgerType,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("asOfDate") LocalDate asOfDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND l.subledgerType = :subledgerType
          AND l.subledgerId IS NOT NULL
          AND (:accountId IS NULL OR l.account.id = :accountId)
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND v.status = 'POSTED'
          AND v.voucherDate <= :asOfDate
        ORDER BY l.subledgerId ASC, v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findLinesForAgingForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("subledgerType") SubledgerType subledgerType,
            @Param("accountId") Long accountId,
            @Param("branchId") Long branchId,
            @Param("asOfDate") LocalDate asOfDate);

    @Query("""
        SELECT DISTINCT v.id FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND l.account.isBankOrCash = true
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
    """)
    List<Long> findVoucherIdsWithCashOrBank(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT DISTINCT v.id FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND l.account.isBankOrCash = true
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
    """)
    List<Long> findVoucherIdsWithCashOrBankForHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    default List<Long> findVoucherIdsWithCashOrBank(
            Long tenantId, Long companyId, LocalDate fromDate, LocalDate toDate) {
        return findVoucherIdsWithCashOrBank(tenantId, companyId, null, fromDate, toDate);
    }

    @Query("""
        SELECT DISTINCT v.id FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND v.fiscalYearId = :fiscalYearId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId)
          AND l.account.isBankOrCash = true
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
    """)
    List<Long> findVoucherIdsWithCashOrBankForFiscalYear(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT DISTINCT v.id FROM JournalVoucherLine l
        JOIN l.journalVoucher v
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND v.fiscalYearId = :fiscalYearId
          AND (CAST(:branchId AS long) IS NULL OR v.branchId = :branchId OR v.branchId IS NULL OR v.branchId = 0)
          AND l.account.isBankOrCash = true
          AND v.status = 'POSTED'
          AND v.voucherDate >= :fromDate
          AND v.voucherDate <= :toDate
    """)
    List<Long> findVoucherIdsWithCashOrBankForFiscalYearAndHeadOffice(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("branchId") Long branchId,
            @Param("fiscalYearId") Long fiscalYearId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
        SELECT l FROM JournalVoucherLine l
        JOIN FETCH l.journalVoucher v
        JOIN FETCH l.account a
        LEFT JOIN FETCH a.accountGroup g
        WHERE l.tenantId = :tenantId
          AND l.companyId = :companyId
          AND v.id IN :voucherIds
        ORDER BY v.voucherDate ASC, v.id ASC, l.lineNumber ASC
    """)
    List<JournalVoucherLine> findLinesByVoucherIds(
            @Param("tenantId") Long tenantId,
            @Param("companyId") Long companyId,
            @Param("voucherIds") List<Long> voucherIds);
}

