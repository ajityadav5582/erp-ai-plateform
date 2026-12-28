package com.erp.business.inventory.domain;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class BarcodeSequenceId implements Serializable {
    private static final long serialVersionUID = 1L;
    private Long tenantId;
    private Long companyId;
}
