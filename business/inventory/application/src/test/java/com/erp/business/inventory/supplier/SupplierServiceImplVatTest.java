package com.erp.business.inventory.supplier;

import com.erp.business.inventory.domain.Supplier;
import com.erp.business.inventory.supplier.dto.SupplierCreateRequest;
import com.erp.business.inventory.supplier.dto.SupplierResponse;
import com.erp.business.inventory.supplier.dto.SupplierUpdateRequest;
import com.erp.business.inventory.supplier.service.SupplierServiceImpl;
import com.erp.business.inventory.infrastructure.persistence.SupplierRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SupplierServiceImplVatTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void createVatRegisteredWithoutNumberThrows() {
        SupplierRepository repo = Mockito.mock(SupplierRepository.class);
        com.erp.business.inventory.supplier.mapper.SupplierMapper mapper = Mockito.mock(com.erp.business.inventory.supplier.mapper.SupplierMapper.class);
        SupplierServiceImpl service = new SupplierServiceImpl(repo, mapper);

        SupplierCreateRequest req = new SupplierCreateRequest(
                "Supplier", "SUP", com.erp.business.inventory.domain.SupplierType.OTHER,
                null, null, null, null, null, null,
                com.erp.business.inventory.domain.Supplier.VatRegistrationStatus.VAT_REGISTERED,
                null, null, null);

        assertThrows(IllegalArgumentException.class, () -> service.createSupplier(1L, 1L, req));
    }

    @Test
    void createVatRegisteredWithTaxIdAutoSyncsVatNumber() {
        SupplierRepository repo = Mockito.mock(SupplierRepository.class);
        com.erp.business.inventory.supplier.mapper.SupplierMapper mapper = Mockito.mock(com.erp.business.inventory.supplier.mapper.SupplierMapper.class);
        SupplierServiceImpl service = new SupplierServiceImpl(repo, mapper);

        SupplierCreateRequest req = new SupplierCreateRequest(
                "Acme Supplies", "SUP-101", com.erp.business.inventory.domain.SupplierType.OTHER,
                "acme@example.com", "9800000000", "Kathmandu", "123456789", 30, "NPR",
                com.erp.business.inventory.domain.Supplier.VatRegistrationStatus.VAT_REGISTERED,
                null, null, null);

        when(repo.save(any(Supplier.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.createSupplier(1L, 10L, req);

        ArgumentCaptor<Supplier> captor = ArgumentCaptor.forClass(Supplier.class);
        verify(repo).save(captor.capture());
        Supplier saved = captor.getValue();

        assertThat(saved.getTaxId()).isEqualTo("123456789");
        assertThat(saved.getVatRegistrationNumber()).isEqualTo("123456789");
        assertThat(saved.getVatRegistrationStatus()).isEqualTo(Supplier.VatRegistrationStatus.VAT_REGISTERED);
    }

    @Test
    void panValidationRejectsNonNineDigits() {
        SupplierCreateRequest invalidPan = new SupplierCreateRequest(
                "Acme Supplies", "SUP-101", com.erp.business.inventory.domain.SupplierType.OTHER,
                "acme@example.com", "9800000000", "Kathmandu", "12345", 30, "NPR",
                com.erp.business.inventory.domain.Supplier.VatRegistrationStatus.PAN_ONLY,
                null, null, null);

        var violations = validator.validate(invalidPan);
        assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("taxId"));

        SupplierCreateRequest validPan = new SupplierCreateRequest(
                "Acme Supplies", "SUP-101", com.erp.business.inventory.domain.SupplierType.OTHER,
                "acme@example.com", "9800000000", "Kathmandu", "987654321", 30, "NPR",
                com.erp.business.inventory.domain.Supplier.VatRegistrationStatus.PAN_ONLY,
                null, null, null);

        assertThat(validator.validate(validPan)).isEmpty();
    }

    @Test
    void listSuppliersPopulatesOver180BalanceInSingleBatchQuery() {
        SupplierRepository repo = Mockito.mock(SupplierRepository.class);
        com.erp.business.inventory.supplier.mapper.SupplierMapper mapper =
                new com.erp.business.inventory.supplier.mapper.SupplierMapper();
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class);
        SupplierServiceImpl service = new SupplierServiceImpl(repo, mapper, jdbc);

        Supplier s1 = Supplier.create(1L, 10L, "Overdue Supplier", "SUP-1",
                com.erp.business.inventory.domain.SupplierType.DISTRIBUTOR,
                null, null, null, "600111222", 30, "NPR");
        ReflectionTestUtils.setField(s1, "id", 101L);

        Supplier s2 = Supplier.create(1L, 10L, "Current Supplier", "SUP-2",
                com.erp.business.inventory.domain.SupplierType.DISTRIBUTOR,
                null, null, null, "600333444", 30, "NPR");
        ReflectionTestUtils.setField(s2, "id", 102L);

        PageRequest pageable = PageRequest.of(0, 10);
        when(repo.findByTenantIdAndCompanyId(1L, 10L, pageable))
                .thenReturn(new PageImpl<>(List.of(s1, s2), pageable, 2));
        when(jdbc.queryForList(contains("FROM purchase_invoices"), any(Object[].class)))
                .thenReturn(List.of(Map.of(
                        "supplier_id", 101L,
                        "over_180_balance", new BigDecimal("25400.50"),
                        "over_180_bill_count", 2L
                )));

        Page<SupplierResponse> result = service.listSuppliers(1L, 10L, pageable);

        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).over180Balance()).isEqualByComparingTo("25400.50");
        assertThat(result.getContent().get(0).over180BillCount()).isEqualTo(2L);
        assertThat(result.getContent().get(1).over180Balance()).isEqualByComparingTo("0.00");
        assertThat(result.getContent().get(1).over180BillCount()).isEqualTo(0L);

        // Single batch query instead of N+1 per supplier
        verify(jdbc, Mockito.times(1)).queryForList(anyString(), any(Object[].class));
    }
}
