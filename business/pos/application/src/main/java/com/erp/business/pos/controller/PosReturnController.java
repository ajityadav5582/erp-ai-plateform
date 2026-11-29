package com.erp.business.pos.controller;

import com.erp.platform.security.annotation.RequiresModule;

import com.erp.business.pos.domain.PosTransaction;
import com.erp.business.pos.service.PosReturnResponse;
import com.erp.business.pos.service.PosReturnService;
import com.erp.business.pos.service.ReturnRequestDto;
import com.erp.business.pos.transaction.dto.PosTransactionResponse;
import com.erp.business.pos.transaction.infrastructure.persistence.PosTransactionRepository;
import com.erp.business.pos.transaction.mapper.PosTransactionMapper;
import com.erp.platform.business.context.BusinessContextAccessor;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/pos/returns")
@RequiredArgsConstructor
@RequiresModule("POS")
public class PosReturnController {

    private final PosReturnService returnService;
    private final PosTransactionRepository transactionRepository;
    private final PosTransactionMapper transactionMapper;
    private final BusinessContextAccessor context;

    @PostMapping("/{transactionId}")
    public ResponseEntity<PosReturnResponse> processReturn(
            @PathVariable Long transactionId,
            @Valid @RequestBody ReturnRequestDto dto) {
        return ResponseEntity.ok(returnService.processSalesReturn(transactionId, dto));
    }

    @GetMapping("/lookup")
    public ResponseEntity<PosTransactionResponse> lookupForReturn(
            @RequestParam("term") String term) {
        Long tenantId = context.getTenantId();
        Long companyId = context.getCompanyId();

        PosTransaction tx = transactionRepository.findByTenantIdAndCompanyIdAndTransactionNumber(tenantId, companyId, term.trim())
                .orElseThrow(() -> new IllegalArgumentException("No transaction found matching: " + term));

        return ResponseEntity.ok(transactionMapper.toResponse(tx));
    }
}

