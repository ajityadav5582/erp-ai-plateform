package com.erp.business.inventory.brands.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

public class BrandNotFoundException extends BaseApiException {
    private static final long serialVersionUID = 1L;

    public BrandNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "BRAND_NOT_FOUND", message);
    }
}
