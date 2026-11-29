package com.erp.business.sales.shared.numbering;

import com.erp.business.sales.shared.infrastructure.persistence.SalesDocumentSequenceRepository;

/**
 * @deprecated Use {@link SalesDocumentNumberService} instead.
 */
@Deprecated
public class DocumentNumberService extends SalesDocumentNumberService {
    public DocumentNumberService(SalesDocumentSequenceRepository sequenceRepository) {
        super(sequenceRepository);
    }
}
