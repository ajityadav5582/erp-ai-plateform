-- V073: Procurement schema alignment for Hibernate DDL validation
-- 1. Add description column to purchase_invoice_lines (PurchaseInvoiceLine entity)
ALTER TABLE IF EXISTS purchase_invoice_lines
    ADD COLUMN IF NOT EXISTS description VARCHAR(500);

-- 2. Add currency column to supplier_payments (SupplierPayment entity)
ALTER TABLE IF EXISTS supplier_payments
    ADD COLUMN IF NOT EXISTS currency VARCHAR(3) NOT NULL DEFAULT 'NPR';
