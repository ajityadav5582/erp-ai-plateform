-- Prompt 3: Inventory Free QTY & Batch/Expiry Completion

ALTER TABLE goods_receipt_lines
    ADD COLUMN IF NOT EXISTS free_qty NUMERIC(19, 6) NOT NULL DEFAULT 0;

ALTER TABLE purchase_invoice_lines
    ADD COLUMN IF NOT EXISTS free_qty NUMERIC(19, 6) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS batch_number VARCHAR(100),
    ADD COLUMN IF NOT EXISTS manufactured_date DATE,
    ADD COLUMN IF NOT EXISTS expiry_date DATE;

ALTER TABLE sales_delivery_lines
    ADD COLUMN IF NOT EXISTS free_qty NUMERIC(19, 6) NOT NULL DEFAULT 0;

ALTER TABLE sales_invoice_lines
    ADD COLUMN IF NOT EXISTS free_qty NUMERIC(19, 6) NOT NULL DEFAULT 0;

ALTER TABLE pos_transaction_lines
    ADD COLUMN IF NOT EXISTS free_qty NUMERIC(19, 6) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS batch_number VARCHAR(100),
    ADD COLUMN IF NOT EXISTS expiry_date DATE;

ALTER TABLE stock_movements
    ADD COLUMN IF NOT EXISTS free_qty NUMERIC(19, 6) NOT NULL DEFAULT 0;
