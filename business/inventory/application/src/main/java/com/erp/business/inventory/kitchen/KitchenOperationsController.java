package com.erp.business.inventory.kitchen;

import com.erp.business.inventory.kitchen.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory")
public class KitchenOperationsController {
    private final KitchenOperationsService service;
    public KitchenOperationsController(KitchenOperationsService service) { this.service = service; }

    @PostMapping("/wastage")
    public ResponseEntity<KitchenOperationResponse> wastage(@RequestBody WastageRequest req) {
        return ResponseEntity.ok(service.recordWastage(req));
    }

    @PostMapping("/batch-prep")
    public ResponseEntity<KitchenOperationResponse> batchPrep(@RequestBody BatchPrepRequest req) {
        return ResponseEntity.ok(service.recordBatchPrep(req));
    }
}
