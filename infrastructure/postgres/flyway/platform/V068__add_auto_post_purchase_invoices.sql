-- ============================================================================
-- V068: Add auto_post_purchase_invoices to company_finance_configs
-- Enables automated posting of supplier invoices and debit notes to GL.
-- ============================================================================

ALTER TABLE company_finance_configs
ADD COLUMN IF NOT EXISTS auto_post_purchase_invoices BOOLEAN NOT NULL DEFAULT true;

