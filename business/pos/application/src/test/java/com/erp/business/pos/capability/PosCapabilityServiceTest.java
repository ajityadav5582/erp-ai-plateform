package com.erp.business.pos.capability;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PosCapabilityServiceTest {

    private final PosCapabilityService service = new PosCapabilityService();

    @Test
    void recognizesHospitalityTypesWithoutMatchingServices() {
        assertThat(service.isRestaurantFamily("RESTAURANT")).isTrue();
        assertThat(service.isRestaurantFamily("CAFE")).isTrue();
        assertThat(service.isRestaurantFamily("hotel")).isTrue();

        assertThat(service.isRestaurantFamily("SERVICES")).isFalse();
        assertThat(service.isRestaurantFamily("GENERAL_RETAIL")).isFalse();
        assertThat(service.isRestaurantFamily("PHARMACY")).isFalse();
        assertThat(service.isRestaurantFamily(null)).isFalse();
    }

    @Test
    void preservesCapabilitiesMatrixForRetailAndServices() {
        PosCapabilities services = service.getCapabilities("SERVICES");
        assertThat(services.orderTypes()).isTrue();
        assertThat(services.serviceSelection()).isTrue();
        assertThat(services.barcodeScanning()).isFalse();

        PosCapabilities pharmacy = service.getCapabilities("PHARMACY");
        assertThat(pharmacy.barcodeScanning()).isTrue();
        assertThat(pharmacy.batchTracking()).isTrue();
    }
}
