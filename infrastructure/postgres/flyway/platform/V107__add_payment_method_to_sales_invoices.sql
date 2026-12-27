-- V107__add_payment_method_to_sales_invoices.sql
-- Store payment_method on sales_invoices for Nepal IRD Schedule 5 print and detail summary metadata.

ALTER TABLE sales_invoices
    ADD COLUMN IF NOT EXISTS payment_method VARCHAR(40);
