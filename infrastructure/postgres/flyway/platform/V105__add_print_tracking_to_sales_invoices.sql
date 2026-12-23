-- V105__add_print_tracking_to_sales_invoices.sql
-- Track print/reprint count and audit metadata on sales_invoices for Nepal IRD compliance.

ALTER TABLE sales_invoices
    ADD COLUMN IF NOT EXISTS print_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_printed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS last_printed_by VARCHAR(100);
