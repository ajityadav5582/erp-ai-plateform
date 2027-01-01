package com.erp.business.pos.reports.salesbook;

import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.platform.common.nepali.date.NepaliDateConverter;
import com.erp.platform.identity.application.BranchScopeGuard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SalesBookServiceTest {

    @Mock
    private PosTransactionRepository repository;

    @Mock
    private BranchScopeGuard branchScopeGuard;

    @Test
    @DisplayName("Converts AD transaction/invoice date to Bikram Sambat in dateBs while keeping ISO dateAd")
    void fetchConvertsAdDateToBikramSambatInDateBs() {
        SalesBookService service = new SalesBookService(repository);
        service.setBranchScopeGuard(branchScopeGuard);

        LocalDate adDate = LocalDate.of(2026, 12, 28); // Poush 2083
        String expectedBs = NepaliDateConverter.format(adDate);

        when(branchScopeGuard.resolveAuthorizedReadBranchWithConsolidated(1L, false)).thenReturn(1L);
        Object[] sqlRow = new Object[]{
                "POS-2083-0001",
                Date.valueOf(adDate),
                "Walk-in Customer",
                "300111222",
                new BigDecimal("1130.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1000.00"),
                new BigDecimal("130.00"),
                "COMPLETED"
        };
        when(repository.findSalesBook(1L, 3L, 3L, 1L)).thenReturn(List.<Object[]>of(sqlRow));

        List<SalesBookRow> rows = service.fetch(1L, 3L, 3L, 1L, false);

        assertThat(rows).hasSize(1);
        SalesBookRow row = rows.get(0);
        assertThat(row.dateAd()).isEqualTo("2026-12-28");
        assertThat(row.dateBs()).isEqualTo(expectedBs);
        assertThat(row.dateBs()).startsWith("2083-09-");
        assertThat(row.dateBs()).isNotEqualTo(row.dateAd());
    }
}
