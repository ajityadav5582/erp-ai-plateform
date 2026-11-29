package com.erp.business.pos.service;

public interface PosReturnService {
    PosReturnResponse processSalesReturn(Long originalTransactionId, ReturnRequestDto dto);
}
