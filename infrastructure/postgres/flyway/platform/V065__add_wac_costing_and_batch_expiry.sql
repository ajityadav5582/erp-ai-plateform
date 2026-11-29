-- V065: Add Moving Weighted Average Cost (WAC) and Batch/Expiry tracking

-- 1. Unit cost on stock_balances to track moving weighted average cost
ALTER TABLE stock_balances ADD COLUMN IF NOT EXISTS unit_cost NUMERIC(19,4) NOT NULL DEFAULT 0.0000;

-- 2. Cost and batch/expiry on stock_movements ledger
ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS unit_cost NUMERIC(19,4);
ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS total_cost NUMERIC(19,4);
ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS batch_number VARCHAR(100);
ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS expiry_date DATE;

CREATE INDEX IF NOT EXISTS idx_stock_movements_batch ON stock_movements (tenant_id, company_id, batch_number);

-- 3. Batch and expiry on procurement goods_receipt_lines
ALTER TABLE goods_receipt_lines ADD COLUMN IF NOT EXISTS batch_number VARCHAR(100);
ALTER TABLE goods_receipt_lines ADD COLUMN IF NOT EXISTS expiry_date DATE;

-- 4. Batch and expiry on sales sales_delivery_lines
ALTER TABLE sales_delivery_lines ADD COLUMN IF NOT EXISTS batch_number VARCHAR(100);
ALTER TABLE sales_delivery_lines ADD COLUMN IF NOT EXISTS expiry_date DATE;

