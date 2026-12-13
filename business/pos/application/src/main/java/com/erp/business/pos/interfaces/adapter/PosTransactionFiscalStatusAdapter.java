package com.erp.business.pos.interfaces.adapter;

import com.erp.business.pos.interfaces.fiscal.PosTransactionFiscalStatusPort;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Adapter implementing {@link PosTransactionFiscalStatusPort} via {@link PosTransactionRepository}.
 */
@Service
@RequiredArgsConstructor
public class PosTransactionFiscalStatusAdapter implements PosTransactionFiscalStatusPort {

    private final PosTransactionRepository posTransactionRepository;

    @Override
    @Transactional
    public void markCbmsSynced(Long posTransactionId, Instant syncTime) {
        if (posTransactionId == null) {
            return;
        }
        posTransactionRepository.findById(posTransactionId).ifPresent(tx -> {
            tx.markCbmsSynced(syncTime, null);
            posTransactionRepository.save(tx);
        });
    }

    @Override
    @Transactional
    public void recordCbmsSyncFailure(Long posTransactionId) {
        if (posTransactionId == null) {
            return;
        }
        posTransactionRepository.findById(posTransactionId).ifPresent(tx -> {
            tx.recordCbmsSyncFailure(null);
            posTransactionRepository.save(tx);
        });
    }
}
