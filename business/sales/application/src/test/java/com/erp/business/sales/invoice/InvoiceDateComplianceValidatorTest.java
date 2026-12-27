package com.erp.business.sales.invoice;

import com.erp.business.sales.invoice.dto.InvoiceDateConstraintsResponse;
import com.erp.business.sales.invoice.infrastructure.persistence.SalesInvoiceRepository;
import com.erp.platform.common.exception.FiscalYearOperationException;
import com.erp.platform.identity.domain.Company;
import com.erp.platform.identity.domain.CompanyFiscalYear;
import com.erp.platform.identity.domain.FiscalYearType;
import com.erp.platform.identity.infrastructure.persistence.CompanyFiscalYearRepository;
import com.erp.platform.identity.infrastructure.persistence.CompanyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceDateComplianceValidatorTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;
    private static final Long BRANCH_ID = 2L;
    private static final Long FY_ID = 5L;
    private static final ZoneId KTM = ZoneId.of("Asia/Kathmandu");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    @Mock private CompanyRepository companyRepository;
    @Mock private CompanyFiscalYearRepository fiscalYearRepository;
    @Mock private SalesInvoiceRepository invoiceRepository;

    private InvoiceDateComplianceValidator validator;
    private Company company;
    private CompanyFiscalYear fiscalYear;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(TODAY.atTime(10, 0).atZone(KTM).toInstant(), KTM);
        validator = new InvoiceDateComplianceValidator(
                companyRepository, fiscalYearRepository, invoiceRepository, fixedClock);

        company = Company.create(TENANT_ID, "CMP", "Himalayan Co");
        company.updateBooksStartDate(LocalDate.of(2026, 8, 1));
        company.updateBooksLockDate(LocalDate.of(2026, 11, 30));

        fiscalYear = CompanyFiscalYear.create(
                TENANT_ID, COMPANY_ID, (short) 1, "2083/84", "2083/84",
                "2083-04-01", "2084-03-32",
                LocalDate.of(2026, 7, 17), LocalDate.of(2027, 7, 16),
                FiscalYearType.NEPALI_BS);

        lenient().when(companyRepository.findById(COMPANY_ID)).thenReturn(Optional.of(company));
        lenient().when(fiscalYearRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, FY_ID))
                .thenReturn(Optional.of(fiscalYear));
        lenient().when(invoiceRepository.findMaxIssuedInvoiceDate(COMPANY_ID, BRANCH_ID, FY_ID))
                .thenReturn(Optional.of(LocalDate.of(2026, 12, 20)));
    }

    @Test
    @DisplayName("Rule 1: locked fiscal year is rejected even before date checks")
    void rejectsLockedFiscalYear() {
        fiscalYear.lock("admin");
        assertThatThrownBy(() -> validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, TODAY))
                .isInstanceOf(FiscalYearOperationException.class)
                .hasMessageContaining("locked");
    }

    @Test
    @DisplayName("Rule 2: future-dated invoice is rejected")
    void rejectsFutureDate() {
        LocalDate tomorrow = TODAY.plusDays(1);
        assertThatThrownBy(() -> validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, tomorrow))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(tomorrow.toString())
                .hasMessageContaining(TODAY.toString());
    }

    @Test
    @DisplayName("Rule 3: date outside fiscal year bounds is rejected")
    void rejectsOutsideFiscalYearBounds() {
        LocalDate beforeFy = LocalDate.of(2026, 7, 16);
        assertThatThrownBy(() -> validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, beforeFy))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2083/84")
                .hasMessageContaining("2026-07-17");
    }

    @Test
    @DisplayName("Rule 4: date before books_start_date is rejected")
    void rejectsBeforeBooksStartDate() {
        LocalDate beforeStart = LocalDate.of(2026, 7, 31);
        assertThatThrownBy(() -> validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, beforeStart))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Books Start Date")
                .hasMessageContaining("2026-08-01");
    }

    @Test
    @DisplayName("Rule 5: date on or before books_lock_date is rejected")
    void rejectsOnOrBeforeBooksLockDate() {
        LocalDate onLock = LocalDate.of(2026, 11, 30);
        assertThatThrownBy(() -> validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, onLock))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Books Lock Date")
                .hasMessageContaining("2026-11-30");
    }

    @Test
    @DisplayName("Rule 6: date earlier than latest issued invoice date is rejected")
    void rejectsBeforeMaxIssuedDate() {
        LocalDate earlier = LocalDate.of(2026, 12, 19);
        assertThatThrownBy(() -> validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, earlier))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Chronological order violation")
                .hasMessageContaining("2026-12-20");
    }

    @Test
    @DisplayName("Accepts valid date equal to maxIssuedInvoiceDate and computes tightest constraints")
    void acceptsValidDateAndComputesConstraints() {
        validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, LocalDate.of(2026, 12, 20));
        validator.validate(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID, TODAY);

        InvoiceDateConstraintsResponse constraints =
                validator.getConstraints(TENANT_ID, COMPANY_ID, BRANCH_ID, FY_ID);
        assertThat(constraints.effectiveMinDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(constraints.effectiveMaxDate()).isEqualTo(TODAY);
    }
}
