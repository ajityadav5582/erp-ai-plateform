package com.erp.business.pos.shared.numbering;

import com.erp.business.pos.shared.infrastructure.persistence.PosDocumentSequenceRepository;

/**
 * @deprecated Use {@link PosDocumentNumberService} instead.
 */
@Deprecated
public class DocumentNumberService extends PosDocumentNumberService {
    public DocumentNumberService(PosDocumentSequenceRepository sequenceRepository) {
        super(sequenceRepository);
    }
}
