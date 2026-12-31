package com.erp.business.finance.application.pdc;

import com.erp.business.finance.domain.pdc.PdcDirection;
import com.erp.business.finance.domain.pdc.PdcPartyType;
import com.erp.business.finance.domain.pdc.PdcSourceType;
import com.erp.business.finance.domain.pdc.PdcStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class PdcDtos {

    private PdcDtos() {
    }

    public record CreatePdcRequest(
            @NotNull(message = "Direction is required") PdcDirection direction,
            @NotBlank(message = "Cheque number is required") String chequeNumber,
            @NotNull(message = "Cheque date is required") LocalDate chequeDate,
            String drawerBankName,
            String bankBranch,
            @NotNull(message = "Party type is required") PdcPartyType partyType,
            Long partyId,
            @NotBlank(message = "Party name is required") String partyName,
            Long depositAccountId,
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
            BigDecimal amount,
            Long branchId,
            LocalDate recordDate,
            String remarks
    ) {
    }

    public record DepositPdcRequest(
            Long depositAccountId,
            LocalDate depositDate,
            String remarks
    ) {
    }

    public record ClearPdcRequest(
            Long depositAccountId,
            LocalDate clearDate,
            String remarks
    ) {
    }

    public record BouncePdcRequest(
            @NotBlank(message = "Bounce reason is required") String bounceReason,
            @DecimalMin(value = "0.00", message = "Bounce charges cannot be negative") BigDecimal bounceCharges,
            LocalDate bounceDate
    ) {
    }

    public record CancelPdcRequest(
            String reason,
            LocalDate cancelDate
    ) {
    }

    public record PdcChequeResponse(
            Long id,
            Long branchId,
            Long fiscalYearId,
            PdcDirection direction,
            PdcSourceType sourceType,
            Long sourceId,
            String chequeNumber,
            LocalDate chequeDate,
            String chequeDateNp,
            String drawerBankName,
            String bankBranch,
            PdcPartyType partyType,
            Long partyId,
            String partyName,
            Long depositAccountId,
            String depositAccountCode,
            String depositAccountName,
            BigDecimal amount,
            BigDecimal bounceCharges,
            PdcStatus status,
            String dueAlertStatus,
            Instant depositedAt,
            Instant clearedAt,
            Instant bouncedAt,
            String bounceReason,
            String remarks,
            Long pdcVoucherId,
            String pdcVoucherNumber,
            Long clearingVoucherId,
            String clearingVoucherNumber,
            Long bounceVoucherId,
            String bounceVoucherNumber,
            Instant chequePrintedAt,
            Integer chequePrintedCount,
            String payeeName,
            Boolean acPayeeOnly,
            Instant createdAt,
            String createdBy,
            Long version
    ) {
    }

    public record PdcSummaryResponse(
            long dueTodayCount,
            BigDecimal dueTodayAmount,
            long overdueCount,
            BigDecimal overdueAmount,
            long upcoming7DaysCount,
            BigDecimal upcoming7DaysAmount,
            long pendingReceivedCount,
            BigDecimal pendingReceivedAmount,
            long pendingIssuedCount,
            BigDecimal pendingIssuedAmount,
            long depositedCount,
            BigDecimal depositedAmount
    ) {
    }

    public record PdcPageResponse(
            List<PdcChequeResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
    }
}
