-- ============================================================================
-- V061: Multi-Invoice Customer Receipts & Advance Allocations
-- Allows a single customer receipt (cash, cheque, bank transfer, QR) to settle
-- multiple sales invoices, or leave an unallocated advance deposit balance.
-- ============================================================================

-- 1. Relax single-invoice constraints on customer_receipts and add unallocated_amount
ALTER TABLE customer_receipts 
    ALTER COLUMN invoice_id DROP NOT NULL;

ALTER TABLE customer_receipts 
    ALTER COLUMN invoice_number DROP NOT NULL;

ALTER TABLE customer_receipts 
    ADD COLUMN IF NOT EXISTS unallocated_amount NUMERIC(19,4) NOT NULL DEFAULT 0.0000;

-- 2. Create customer_receipt_allocations table
CREATE TABLE IF NOT EXISTS customer_receipt_allocations (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    receipt_id BIGINT NOT NULL REFERENCES customer_receipts(id) ON DELETE CASCADE,
    sales_invoice_id BIGINT NOT NULL REFERENCES sales_invoices(id),
    invoice_number VARCHAR(60) NOT NULL,
    allocated_amount NUMERIC(19,4) NOT NULL,
    discount_amount NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version INTEGER NOT NULL DEFAULT 0
);

-- Index for searching allocations by receipt
CREATE INDEX IF NOT EXISTS idx_cra_tenant_company_receipt 
    ON customer_receipt_allocations (tenant_id, company_id, receipt_id);

-- Index for searching allocations by sales invoice
CREATE INDEX IF NOT EXISTS idx_cra_tenant_company_invoice 
    ON customer_receipt_allocations (tenant_id, company_id, sales_invoice_id);

-- 3. Backfill allocations for existing single-invoice receipts
INSERT INTO customer_receipt_allocations (
    tenant_id,
    company_id,
    receipt_id,
    sales_invoice_id,
    invoice_number,
    allocated_amount,
    discount_amount,
    created_at,
    created_by,
    version
)
SELECT 
    cr.tenant_id,
    cr.company_id,
    cr.id,
    cr.invoice_id,
    COALESCE(cr.invoice_number, si.invoice_number, 'LEGACY'),
    cr.amount,
    0.0000,
    cr.created_at,
    cr.created_by,
    0
FROM customer_receipts cr
JOIN sales_invoices si ON si.id = cr.invoice_id
WHERE cr.invoice_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM customer_receipt_allocations cra 
      WHERE cra.receipt_id = cr.id AND cra.sales_invoice_id = cr.invoice_id
  );

