package com.erp.business.inventory.provisioning;

import com.erp.business.inventory.domain.Unit;
import com.erp.business.inventory.domain.UnitDimension;
import com.erp.business.inventory.domain.UomConversion;
import com.erp.business.inventory.domain.Warehouse;
import com.erp.business.inventory.domain.WarehouseType;
import com.erp.business.inventory.infrastructure.persistence.UnitRepository;
import com.erp.business.inventory.infrastructure.persistence.UomConversionRepository;
import com.erp.business.inventory.infrastructure.persistence.WarehouseRepository;
import com.erp.platform.shared.event.CompanyCreatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryCompanyProvisioningListenerTest {

    @Mock private UnitRepository unitRepository;
    @Mock private UomConversionRepository uomConversionRepository;
    @Mock private WarehouseRepository warehouseRepository;

    @Test
    @DisplayName("onCompanyCreated seeds canonical units and KG->G, LTR->ML conversions without duplicating existing LTR")
    void onCompanyCreated_seedsUnitsAndBaseConversionsIdempotently() {
        InventoryCompanyProvisioningListener listener =
                new InventoryCompanyProvisioningListener(unitRepository, uomConversionRepository, null);

        Map<String, Unit> store = new HashMap<>();
        Unit existingLtr = Unit.create(1L, 99L, "Liter", "LTR", UnitDimension.VOLUME, "L", 3);
        ReflectionTestUtils.setField(existingLtr, "id", 10L);
        store.put("LTR", existingLtr);

        AtomicLong idGen = new AtomicLong(11L);
        when(unitRepository.findByTenantIdAndCompanyIdAndCode(eq(1L), eq(99L), any())).thenAnswer(inv -> {
            String code = inv.getArgument(2);
            return Optional.ofNullable(store.get(code));
        });
        when(unitRepository.save(any(Unit.class))).thenAnswer(inv -> {
            Unit u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", idGen.getAndIncrement());
            store.put(u.getCode(), u);
            return u;
        });
        when(uomConversionRepository.findActiveCompanyConversion(eq(1L), eq(99L), any(), any()))
                .thenReturn(Optional.empty());

        listener.onCompanyCreated(new CompanyCreatedEvent(
                1L, 99L, "PAN-99", "Himalayan Kitchen", "123456789", true, "RESTAURANT", 5L));

        assertThat(store.keySet()).containsExactlyInAnyOrder(
                "PCS", "KG", "G", "LTR", "ML", "PKT", "BOX", "PLATE", "PORTION");

        ArgumentCaptor<UomConversion> convCaptor = ArgumentCaptor.forClass(UomConversion.class);
        org.mockito.Mockito.verify(uomConversionRepository, org.mockito.Mockito.times(2))
                .save(convCaptor.capture());

        assertThat(convCaptor.getAllValues())
                .extracting(c -> c.getFromUnit().getCode() + "->" + c.getToUnit().getCode() + "=" + c.getConversionFactor().stripTrailingZeros())
                .containsExactlyInAnyOrder("KG->G=1000", "LTR->ML=1000");
    }

    @Test
    @DisplayName("onCompanyCreated enables allowNegativeStock on WH-MAIN for hospitality businesses only")
    void onCompanyCreated_enablesNegativeStockOnlyForHospitality() {
        InventoryCompanyProvisioningListener listener =
                new InventoryCompanyProvisioningListener(unitRepository, uomConversionRepository, warehouseRepository);

        when(unitRepository.findByTenantIdAndCompanyIdAndCode(any(), any(), any())).thenReturn(Optional.empty());
        when(unitRepository.save(any(Unit.class))).thenAnswer(inv -> {
            Unit u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 1L);
            return u;
        });

        Warehouse restaurantWh = Warehouse.create(1L, 10L, "WH-MAIN", "Main Store", WarehouseType.GENERAL, 5L, null, null);
        when(warehouseRepository.findByTenantIdAndCompanyIdAndCode(1L, 10L, "WH-MAIN"))
                .thenReturn(Optional.of(restaurantWh));

        listener.onCompanyCreated(new CompanyCreatedEvent(
                1L, 10L, "PAN-10", "AK Restaurant", "601234567", true, "RESTAURANT", 1L));

        assertThat(restaurantWh.getAllowNegativeStock()).isTrue();
        org.mockito.Mockito.verify(warehouseRepository).save(restaurantWh);

        Warehouse retailWh = Warehouse.create(1L, 11L, "WH-MAIN", "Main Store", WarehouseType.GENERAL, 6L, null, null);
        listener.onCompanyCreated(new CompanyCreatedEvent(
                1L, 11L, "PAN-11", "City Pharmacy", "601234568", true, "PHARMACY", 1L));

        assertThat(retailWh.getAllowNegativeStock()).isFalse();
    }
}
