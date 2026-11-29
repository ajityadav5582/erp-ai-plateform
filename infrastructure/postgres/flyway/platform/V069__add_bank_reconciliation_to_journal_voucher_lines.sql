-- ============================================================================
-- V069: Add Bank Reconciliation (BRS) fields to journal_voucher_lines
-- Supports Bank Reconciliation Statements and transaction clearance tracking.
-- ============================================================================

ALTER TABLE journal_voucher_lines
    ADD COLUMN IF NOT EXISTS is_reconciled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS cleared_at DATE,
    ADD COLUMN IF NOT EXISTS bank_reference VARCHAR(100),
    ADD COLUMN IF NOT EXISTS reconciled_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS reconciled_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX IF NOT EXISTS idx_jvl_bank_reconciliation
    ON journal_voucher_lines (tenant_id, company_id, account_id, is_reconciled);

