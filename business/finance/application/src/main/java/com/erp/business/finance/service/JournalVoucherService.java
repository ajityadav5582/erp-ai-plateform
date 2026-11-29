package com.erp.business.finance.service;

import com.erp.business.finance.domain.JournalVoucherStatus;
import com.erp.business.finance.domain.JournalVoucherType;
import com.erp.business.finance.dto.CreateJournalVoucherRequest;
import com.erp.business.finance.dto.JournalVoucherResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

public interface JournalVoucherService {

    JournalVoucherResponse createVoucher(Long tenantId, Long companyId, CreateJournalVoucherRequest request, String actor);

    JournalVoucherResponse postVoucher(Long tenantId, Long companyId, Long voucherId, String actor);

    JournalVoucherResponse cancelVoucher(Long tenantId, Long companyId, Long voucherId, String reason, String actor);

    JournalVoucherResponse reverseVoucher(Long tenantId, Long companyId, Long voucherId, com.erp.business.finance.dto.ReverseVoucherRequest request, String actor);

    JournalVoucherResponse getById(Long tenantId, Long companyId, Long id);

    Page<JournalVoucherResponse> findVouchers(
            Long tenantId,
            Long companyId,
            JournalVoucherType voucherType,
            JournalVoucherStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            String sourceModule,
            Pageable pageable
    );
}

