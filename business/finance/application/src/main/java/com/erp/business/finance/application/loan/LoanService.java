package com.erp.business.finance.application.loan;

import com.erp.business.finance.application.loan.dto.BookYearEndInterestRequest;
import com.erp.business.finance.application.loan.dto.ChangeLoanRateRequest;
import com.erp.business.finance.application.loan.dto.CreateLoanRequest;
import com.erp.business.finance.application.loan.dto.LoanDetailResponse;
import com.erp.business.finance.application.loan.dto.LoanListResponse;
import com.erp.business.finance.application.loan.dto.LoanPaymentResponse;
import com.erp.business.finance.application.loan.dto.LoanResponse;
import com.erp.business.finance.application.loan.dto.LoanStatementResponse;
import com.erp.business.finance.application.loan.dto.LoansSummaryReportResponse;
import com.erp.business.finance.application.loan.dto.RecordLoanPaymentRequest;
import com.erp.business.finance.application.loan.dto.UpdateLoanRequest;
import com.erp.business.finance.application.loan.dto.YearEndInterestPreviewResponse;
import com.erp.business.finance.domain.loan.LoanStatus;
import com.erp.business.finance.domain.loan.LoanType;

public interface LoanService {

    LoanResponse createLoan(Long tenantId, Long companyId, CreateLoanRequest request, String actor);

    LoanResponse updateLoan(Long tenantId, Long companyId, Long loanId, UpdateLoanRequest request, String actor);

    LoanListResponse listLoans(Long tenantId, Long companyId, Long branchId, LoanStatus status, LoanType loanType);

    LoanDetailResponse getLoanDetail(Long tenantId, Long companyId, Long id);

    LoanPaymentResponse recordPayment(Long tenantId, Long companyId, Long loanId,
                                      RecordLoanPaymentRequest request, String actor);

    LoanPaymentResponse cancelPayment(Long tenantId, Long companyId, Long loanId, Long paymentId,
                                      String reason, String actor);

    LoanDetailResponse changeRate(Long tenantId, Long companyId, Long loanId,
                                  ChangeLoanRateRequest request, String actor);

    LoanResponse closeLoan(Long tenantId, Long companyId, Long loanId, String actor);

    YearEndInterestPreviewResponse getYearEndInterestPreview(Long tenantId, Long companyId,
                                                             Long branchId, Long fiscalYearId);

    YearEndInterestPreviewResponse bookYearEndInterest(Long tenantId, Long companyId, Long branchId,
                                                       BookYearEndInterestRequest request, String actor);

    LoanStatementResponse getLoanStatement(Long tenantId, Long companyId, Long loanId, Long fiscalYearId);

    LoansSummaryReportResponse getLoansSummaryReport(Long tenantId, Long companyId,
                                                     Long branchId, Long fiscalYearId);
}
