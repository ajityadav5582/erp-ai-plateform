-- =============================================================================
-- Migration V076: Add hs_code column to sales_invoice_lines
-- Supports Nepal IRD Schedule 5 (Tax Invoice) Harmonized System (HS) Code mandate
-- =============================================================================

ALTER TABLE sales_invoice_lines
    ADD COLUMN IF NOT EXISTS hs_code VARCHAR(20);

