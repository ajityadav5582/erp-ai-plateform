-- V066: Add Landed Cost Allocation to Goods Receipts (Freight, Customs, Insurance)

ALTER TABLE goods_receipt_lines ADD COLUMN IF NOT EXISTS landed_cost_allocated NUMERIC(19,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE goods_receipt_lines ADD COLUMN IF NOT EXISTS effective_unit_cost NUMERIC(19,4) NOT NULL DEFAULT 0.0000;

CREATE TABLE IF NOT EXISTS goods_receipt_landed_costs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    goods_receipt_id BIGINT NOT NULL,
    charge_type VARCHAR(50) NOT NULL,
    amount NUMERIC(19,4) NOT NULL,
    vendor_id BIGINT,
    vendor_name VARCHAR(255),
    reference_number VARCHAR(100),
    description TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_gr_landed_costs_receipt ON goods_receipt_landed_costs (tenant_id, company_id, goods_receipt_id);

