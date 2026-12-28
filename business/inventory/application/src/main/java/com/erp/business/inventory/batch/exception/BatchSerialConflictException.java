package com.erp.business.inventory.batch.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

/**
 * Thrown with HTTP 409 Conflict when an opt-in batch/expiry or serial rule is violated
 * (expired stock under FEFO, insufficient batch/serial availability, or duplicate serial receipt).
 */
public class BatchSerialConflictException extends BaseApiException {

    private static final long serialVersionUID = 1L;

    public BatchSerialConflictException(String message) {
        super(HttpStatus.CONFLICT, "BATCH_SERIAL_CONFLICT", message);
    }
}
