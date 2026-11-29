package com.erp.business.finance.service;

import com.erp.business.finance.dto.ExecuteYearEndClosingRequest;
import com.erp.business.finance.dto.YearEndClosingPreviewResponse;
import com.erp.business.finance.dto.YearEndClosingResultResponse;

/**
 * Service for Year-End Closing & Opening Balance Rollover (आर्थिक वर्ष अन्त्य हिसाब मिलान तथा मौज्दात सार्ने सेवा).
 */
public interface YearEndClosingService {

    /**
     * Previews the financial position, net profit/loss, and nominal accounts to be zeroed out
     * for a given fiscal year.
     */
    YearEndClosingPreviewResponse previewClosing(Long tenantId, Long companyId, Long fiscalYearId);

    /**
     * Executes the year-end closing:
     * 1. Posts an auto-balanced closing journal voucher zeroing all revenue and expense accounts into Retained Earnings.
     * 2. Rolls forward Balance Sheet ending balances into opening balances.
     * 3. Locks the closed fiscal year.
     * 4. Activates the next fiscal year if specified.
     */
    YearEndClosingResultResponse executeClosing(Long tenantId, Long companyId, ExecuteYearEndClosingRequest request, String actor);
}

