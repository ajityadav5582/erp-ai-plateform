package com.erp.business.inventory.uom.service;

import com.erp.business.inventory.domain.Item;
import com.erp.business.inventory.domain.ItemType;
import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.UomConversion;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.UomConversionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UomConversionServiceImplTest {

    private static final Long TENANT_ID = 1L;
    private static final Long COMPANY_ID = 10L;

    @Mock private UomConversionRepository conversionRepository;
    @Mock private UnitRepository unitRepository;
    @Mock private ItemRepository itemRepository;

    private UomConversionServiceImpl service;

    private Unit kg;
    private Unit gram;
    private Unit plate;

    @BeforeEach
    void setUp() {
        service = new UomConversionServiceImpl(conversionRepository, unitRepository, itemRepository);

        kg = unit(1L, "KG", "Kilogram", UnitDimension.MASS, 3);
        gram = unit(2L, "G", "Gram", UnitDimension.MASS, 3);
        plate = unit(3L, "PLATE", "Plate", UnitDimension.COUNT, 0);

        lenient().when(unitRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 1L)).thenReturn(Optional.of(kg));
        lenient().when(unitRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 2L)).thenReturn(Optional.of(gram));
        lenient().when(unitRepository.findByTenantIdAndCompanyIdAndId(TENANT_ID, COMPANY_ID, 3L)).thenReturn(Optional.of(plate));
    }

    @Test
    @DisplayName("convert handles direct and inverse company conversions with recipe precision")
    void convert_handlesDirectAndInverse() {
        UomConversion kgToG = UomConversion.create(TENANT_ID, COMPANY_ID, kg, gram, null, new BigDecimal("1000"));
        when(conversionRepository.findActiveCompanyConversion(TENANT_ID, COMPANY_ID, 2L, 1L)).thenReturn(Optional.empty());
        when(conversionRepository.findActiveCompanyConversion(TENANT_ID, COMPANY_ID, 1L, 2L)).thenReturn(Optional.of(kgToG));

        BigDecimal result = service.convert(TENANT_ID, COMPANY_ID, null, 2L, 1L, new BigDecimal("132"), true);
        assertThat(result).isEqualByComparingTo("0.132000");
    }

    @Test
    @DisplayName("convert prefers item-level override over company-wide conversion")
    void convert_prefersItemOverride() {
        Item sugar = Item.create(TENANT_ID, COMPANY_ID, "RAW-SGR", "Sugar", kg, BigDecimal.TEN,
                Item.ItemChanges.builder().itemType(ItemType.RAW_MATERIAL).build());
        ReflectionTestUtils.setField(sugar, "id", 50L);

        UomConversion itemOverride = UomConversion.create(TENANT_ID, COMPANY_ID, plate, gram, sugar, new BigDecimal("250"));
        when(conversionRepository.findActiveItemConversion(TENANT_ID, COMPANY_ID, 50L, 3L, 2L))
                .thenReturn(Optional.of(itemOverride));

        BigDecimal result = service.convert(TENANT_ID, COMPANY_ID, 50L, 3L, 2L, new BigDecimal("2"), true);
        assertThat(result).isEqualByComparingTo("500.000000");
    }

    @Test
    @DisplayName("convert rejects incompatible unit dimensions when no item override exists")
    void convert_rejectsIncompatibleDimensions() {
        assertThatThrownBy(() -> service.convert(TENANT_ID, COMPANY_ID, null, 3L, 1L, BigDecimal.ONE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Incompatible unit dimensions");
    }

    private Unit unit(Long id, String code, String name, UnitDimension dimension, int scale) {
        Unit u = Unit.create(TENANT_ID, COMPANY_ID, name, code, dimension, code.toLowerCase(), scale, null, null, null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }
}

