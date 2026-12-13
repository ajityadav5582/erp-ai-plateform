-- Migration: V084
-- Description: Add composite indexes to accelerate branch-scoped and period-based procurement analytics queries.

CREATE INDEX IF NOT EXISTS idx_pr_analytics_scope_date
    ON purchase_requisitions (tenant_id, company_id, branch_id, request_date);

CREATE INDEX IF NOT EXISTS idx_po_analytics_scope_date
    ON purchase_orders (tenant_id, company_id, branch_id, order_date);

CREATE INDEX IF NOT EXISTS idx_po_analytics_expected_delivery
    ON purchase_orders (tenant_id, company_id, branch_id, status, expected_delivery_date);

CREATE INDEX IF NOT EXISTS idx_grn_analytics_scope_date
    ON goods_receipts (tenant_id, company_id, branch_id, receipt_date);

CREATE INDEX IF NOT EXISTS idx_grn_analytics_stock_post
    ON goods_receipts (tenant_id, company_id, branch_id, status, stock_post_status);

CREATE INDEX IF NOT EXISTS idx_pinv_analytics_scope_date
    ON purchase_invoices (tenant_id, company_id, branch_id, invoice_date);

CREATE INDEX IF NOT EXISTS idx_pinv_analytics_due_date
    ON purchase_invoices (tenant_id, company_id, branch_id, status, due_date);

CREATE INDEX IF NOT EXISTS idx_pret_analytics_scope_date
    ON purchase_returns (tenant_id, company_id, branch_id, return_date);

CREATE INDEX IF NOT EXISTS idx_spay_analytics_scope_date
    ON supplier_payments (tenant_id, company_id, branch_id, payment_date);
