package com.erp.business.inventory.items.barcode;

import com.erp.business.inventory.domain.BarcodeSequence;
import com.erp.business.inventory.infrastructure.persistence.BarcodeSequenceRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemBarcodeRepository;
import com.erp.business.inventory.infrastructure.persistence.ItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates monotonic, non-reusable, non-colliding in-store EAN-13 barcodes
 * prefixed with {@code 20}.
 */
@Service
@RequiredArgsConstructor
public class InStoreBarcodeServiceImpl implements InStoreBarcodeService {

    public static final String IN_STORE_PREFIX = "20";
    private static final long MAX_SEQUENCE = 9_999_999_999L;
    private static final int MAX_COLLISION_SKIP = 10_000;

    private final BarcodeSequenceRepository sequenceRepository;
    private final ItemRepository itemRepository;
    private final ItemBarcodeRepository itemBarcodeRepository;

    @Override
    @Transactional
    public String generateNextEan13(Long tenantId, Long companyId) {
        if (tenantId == null || companyId == null) {
            throw new IllegalArgumentException("Tenant and company are required to generate a barcode");
        }

        BarcodeSequence sequence = loadOrCreateLocked(tenantId, companyId);

        for (int attempt = 0; attempt < MAX_COLLISION_SKIP; attempt++) {
            long seq = sequence.consumeAndAdvance();
            if (seq < 1L || seq > MAX_SEQUENCE) {
                throw new IllegalStateException("In-store EAN-13 sequence exhausted for company " + companyId);
            }
            String candidate = formatEan13FromSequence(seq);
            boolean existsPrimary = itemRepository.existsByTenantIdAndCompanyIdAndBarcode(tenantId, companyId, candidate);
            boolean existsAdditional = itemBarcodeRepository.existsByTenantIdAndCompanyIdAndBarcode(tenantId, companyId, candidate);
            if (!existsPrimary && !existsAdditional) {
                sequenceRepository.save(sequence);
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to allocate a non-colliding in-store EAN-13 barcode");
    }

    private BarcodeSequence loadOrCreateLocked(Long tenantId, Long companyId) {
        return sequenceRepository.findForUpdate(tenantId, companyId)
                .orElseGet(() -> {
                    try {
                        sequenceRepository.saveAndFlush(BarcodeSequence.init(tenantId, companyId));
                    } catch (DataIntegrityViolationException ignored) {
                        // Concurrent transaction inserted the initial sequence row first; reload under lock below.
                    }
                    return sequenceRepository.findForUpdate(tenantId, companyId)
                            .orElseThrow(() -> new IllegalStateException("Failed to initialize barcode sequence"));
                });
    }

    public static String formatEan13FromSequence(long sequence) {
        if (sequence < 0 || sequence > MAX_SEQUENCE) {
            throw new IllegalArgumentException("Sequence out of range for 10-digit EAN-13 body: " + sequence);
        }
        String base12 = IN_STORE_PREFIX + String.format("%010d", sequence);
        return base12 + computeEan13CheckDigit(base12);
    }

    public static int computeEan13CheckDigit(String twelveDigits) {
        if (twelveDigits == null || !twelveDigits.matches("\\d{12}")) {
            throw new IllegalArgumentException("EAN-13 base must be exactly 12 digits");
        }
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int digit = twelveDigits.charAt(i) - '0';
            sum += (i % 2 == 0) ? digit : digit * 3;
        }
        return (10 - (sum % 10)) % 10;
    }

    public static boolean isValidEan13(String code) {
        if (code == null || !code.matches("\\d{13}")) {
            return false;
        }
        int expected = computeEan13CheckDigit(code.substring(0, 12));
        int actual = code.charAt(12) - '0';
        return expected == actual;
    }
}
