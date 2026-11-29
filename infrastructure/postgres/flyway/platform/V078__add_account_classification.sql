-- Migration: V078__add_account_classification.sql
-- Description: Replace account-code prefix heuristics with explicit account classifications
-- Adds classification column to accounts table and backfills existing accounts.

-- 1. Add classification column to accounts
ALTER TABLE accounts
    ADD COLUMN IF NOT EXISTS classification VARCHAR(50);

-- 2. Backfill existing accounts based on code, root_type, and flags
-- Liquid / Cash & Bank
UPDATE accounts SET classification = 'CASH'
WHERE classification IS NULL AND (code = '1010' OR (is_bank_or_cash = true AND code LIKE '101%'));

UPDATE accounts SET classification = 'BANK'
WHERE classification IS NULL AND (code = '1020' OR (is_bank_or_cash = true AND code LIKE '1020%'));

UPDATE accounts SET classification = 'DIGITAL_WALLET'
WHERE classification IS NULL AND code = '1021';

UPDATE accounts SET classification = 'CARD_CLEARING'
WHERE classification IS NULL AND code = '1022';

UPDATE accounts SET classification = 'BANK'
WHERE classification IS NULL AND is_bank_or_cash = true;

-- Receivables & Payables Control Accounts
UPDATE accounts SET classification = 'ACCOUNTS_RECEIVABLE'
WHERE classification IS NULL AND (code = '1030' OR code LIKE '103%');

UPDATE accounts SET classification = 'ACCOUNTS_PAYABLE'
WHERE classification IS NULL AND (code = '2010' OR code LIKE '201%');

UPDATE accounts SET classification = 'CUSTOMER_ADVANCE'
WHERE classification IS NULL AND (code = '2020' OR code LIKE '202%');

-- Taxes & Statutory Liabilities
UPDATE accounts SET classification = 'OUTPUT_VAT'
WHERE classification IS NULL AND (code = '2030' OR code LIKE '203%');

UPDATE accounts SET classification = 'INPUT_VAT'
WHERE classification IS NULL AND (code = '2040' OR code LIKE '204%');

UPDATE accounts SET classification = 'TDS_PAYABLE'
WHERE classification IS NULL AND (code = '2050' OR code LIKE '205%');

-- Inventories & Fixed Assets
UPDATE accounts SET classification = 'INVENTORY'
WHERE classification IS NULL AND (code = '1040' OR code LIKE '104%');

UPDATE accounts SET classification = 'FIXED_ASSET'
WHERE classification IS NULL AND (code LIKE '12%' OR code LIKE '13%');

-- Other Current / Non-Current Assets
UPDATE accounts SET classification = 'OTHER_CURRENT_ASSET'
WHERE classification IS NULL AND root_type = 'ASSET';

-- Equities
UPDATE accounts SET classification = 'SHARE_CAPITAL'
WHERE classification IS NULL AND (code = '3010' OR code LIKE '301%');

UPDATE accounts SET classification = 'RETAINED_EARNINGS'
WHERE classification IS NULL AND (code = '3020' OR code LIKE '302%');

UPDATE accounts SET classification = 'OTHER_EQUITY'
WHERE classification IS NULL AND root_type = 'EQUITY';

-- Revenues
UPDATE accounts SET classification = 'OPERATING_REVENUE'
WHERE classification IS NULL AND root_type = 'REVENUE';

-- COGS & Operating Expenses
UPDATE accounts SET classification = 'COST_OF_GOODS_SOLD'
WHERE classification IS NULL AND root_type = 'EXPENSE' AND (code LIKE '50%' OR code LIKE '5%');

UPDATE accounts SET classification = 'PAYROLL_EXPENSE'
WHERE classification IS NULL AND (code = '6020' OR code LIKE '602%');

UPDATE accounts SET classification = 'OPERATING_EXPENSE'
WHERE classification IS NULL AND root_type = 'EXPENSE';

-- Other Liabilities
UPDATE accounts SET classification = 'OTHER_CURRENT_LIABILITY'
WHERE classification IS NULL AND root_type = 'LIABILITY';

-- 3. Create index for classification lookups
CREATE INDEX IF NOT EXISTS idx_accounts_classification
    ON accounts (tenant_id, company_id, classification);

