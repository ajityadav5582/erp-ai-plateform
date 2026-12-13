package com.erp.business.inventory.brands.exception;

import com.erp.platform.common.exception.BaseApiException;
import org.springframework.http.HttpStatus;

public class DuplicateBrandNameException extends BaseApiException {
    private static final long serialVersionUID = 1L;

    public DuplicateBrandNameException(String name) {
        super(HttpStatus.CONFLICT, "DUPLICATE_BRAND_NAME",
                "A brand with name '" + name + "' already exists for this company");
    }
}
