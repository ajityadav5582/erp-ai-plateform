-- Migration: V077__add_branch_and_payment_routing_to_finance.sql
-- Description: Add branch_id to accounts and default QR/Card accounts to company_finance_configs
-- for branch-specific cash/till accounting and multi-payment routing (Cash, Bank QR/Fonepay, Card, Credit).

-- 1. Add branch_id to accounts for branch-specific cash tills and bank accounts
ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS branch_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_accounts_branch
    ON accounts (tenant_id, company_id, branch_id);

-- 2. Add default QR and Card clearing accounts to company_finance_configs
ALTER TABLE company_finance_configs
    ADD COLUMN IF NOT EXISTS default_qr_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS default_card_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT;

-- 3. Backfill default_qr_account_id and default_card_account_id with default_bank_account_id where not set
UPDATE company_finance_configs
SET default_qr_account_id = default_bank_account_id
WHERE default_qr_account_id IS NULL AND default_bank_account_id IS NOT NULL;

UPDATE company_finance_configs
SET default_card_account_id = default_bank_account_id
WHERE default_card_account_id IS NULL AND default_bank_account_id IS NOT NULL;

