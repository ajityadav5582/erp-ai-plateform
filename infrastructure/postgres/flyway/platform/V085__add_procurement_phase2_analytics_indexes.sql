-- Migration: V085
-- Description: Composite indexes to optimize Phase 2 procurement breakdown, landed cost, and 3-way variance queries.

CREATE INDEX IF NOT EXISTS idx_gr_landed_costs_charge
    ON goods_receipt_landed_costs (tenant_id, company_id, goods_receipt_id, charge_type);

CREATE INDEX IF NOT EXISTS idx_pr_returns_scope_supplier_date
    ON purchase_returns (tenant_id, company_id, branch_id, supplier_id, return_date);

CREATE INDEX IF NOT EXISTS idx_pinv_lines_scope_item
    ON purchase_invoice_lines (tenant_id, company_id, item_id);
