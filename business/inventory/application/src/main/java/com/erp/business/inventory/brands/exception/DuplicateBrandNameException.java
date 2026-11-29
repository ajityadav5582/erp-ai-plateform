package com.erp.business.inventory.brands.exception;

public class DuplicateBrandNameException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public DuplicateBrandNameException(String name) {
        super("A brand with name '" + name + "' already exists for this company");
    }
}
