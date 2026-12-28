package com.erp.business.inventory.items.barcode;

import com.erp.business.inventory.domain.BarcodeSequence;
import com.erp.business.inventory.domain.BarcodeSequenceId;
import com.erp.business.inventory.infrastructure.persistence.BarcodeSequenceRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemBarcodeRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InStoreBarcodeServiceImplTest {

    private BarcodeSequenceRepository sequenceRepository;
    private ItemRepository itemRepository;
    private ItemBarcodeRepository itemBarcodeRepository;
    private InStoreBarcodeServiceImpl service;

    @BeforeEach
    void setUp() {
        sequenceRepository = mock(BarcodeSequenceRepository.class);
        itemRepository = mock(ItemRepository.class);
        itemBarcodeRepository = mock(ItemBarcodeRepository.class);
        service = new InStoreBarcodeServiceImpl(sequenceRepository, itemRepository, itemBarcodeRepository);
    }

    @Test
    @DisplayName("Generated codes start with 20, have 13 digits, pass EAN-13 check digit validation, and never repeat or reuse")
    void generatesUniqueNonReusedEan13CodesWithPrefix20() {
        BarcodeSequence seq = BarcodeSequence.init(1L, 10L);
        when(sequenceRepository.findForUpdate(1L, 10L)).thenReturn(Optional.of(seq));
        when(sequenceRepository.save(any(BarcodeSequence.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemRepository.existsByTenantIdAndCompanyIdAndBarcode(eq(1L), eq(10L), any())).thenReturn(false);
        when(itemBarcodeRepository.existsByTenantIdAndCompanyIdAndBarcode(eq(1L), eq(10L), any())).thenReturn(false);

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 15; i++) {
            String code = service.generateNextEan13(1L, 10L);
            assertThat(code).startsWith("20").hasSize(13).containsOnlyDigits();
            assertThat(InStoreBarcodeServiceImpl.isValidEan13(code)).isTrue();
            assertThat(seen.add(code)).isTrue();
        }
        assertThat(seq.getNextSeq()).isEqualTo(16L);
    }

    @Test
    @DisplayName("Skips colliding barcodes already saved on items or item_barcodes without reusing sequence")
    void skipsExistingBarcodeCollision() {
        BarcodeSequence seq = BarcodeSequence.init(1L, 10L);
        String firstCandidate = InStoreBarcodeServiceImpl.formatEan13FromSequence(1L);
        String secondCandidate = InStoreBarcodeServiceImpl.formatEan13FromSequence(2L);

        when(sequenceRepository.findForUpdate(1L, 10L)).thenReturn(Optional.of(seq));
        when(sequenceRepository.save(any(BarcodeSequence.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemRepository.existsByTenantIdAndCompanyIdAndBarcode(1L, 10L, firstCandidate)).thenReturn(true);
        when(itemRepository.existsByTenantIdAndCompanyIdAndBarcode(1L, 10L, secondCandidate)).thenReturn(false);
        when(itemBarcodeRepository.existsByTenantIdAndCompanyIdAndBarcode(eq(1L), eq(10L), any())).thenReturn(false);

        String allocated = service.generateNextEan13(1L, 10L);

        assertThat(allocated).isEqualTo(secondCandidate);
        assertThat(InStoreBarcodeServiceImpl.isValidEan13(allocated)).isTrue();
        assertThat(seq.getNextSeq()).isEqualTo(3L);
    }
}
