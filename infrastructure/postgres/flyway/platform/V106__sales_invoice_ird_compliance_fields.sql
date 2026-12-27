-- V106__sales_invoice_ird_compliance_fields.sql
-- Adds Nepal IRD compliance fields for SalesInvoice issuing, print tracking, and company book closing lock date.

ALTER TABLE companies
    ADD COLUMN IF NOT EXISTS books_closed_up_to DATE;

ALTER TABLE sales_invoices
    ADD COLUMN IF NOT EXISTS invoice_type VARCHAR(32) NOT NULL DEFAULT 'TAX_INVOICE',
    ADD COLUMN IF NOT EXISTS first_printed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS printed_by VARCHAR(100);

ALTER TABLE sales_invoice_lines
    ADD COLUMN IF NOT EXISTS excise_amount NUMERIC(19,4) NOT NULL DEFAULT 0;
