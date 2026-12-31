-- ============================================================================
-- V127: Post-Dated Cheques (PDC) Register & Default PDC Holding GL Accounts
-- ============================================================================

-- 1. Extend company_finance_configs with PDC holding accounts
ALTER TABLE company_finance_configs
    ADD COLUMN IF NOT EXISTS default_pdc_receivable_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS default_pdc_payable_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT;

-- 2. Idempotently seed 1025 (Cheques in Hand / PDC Receivable) per existing COA company
INSERT INTO accounts (
    tenant_id, company_id, account_group_id, code, name, name_nepali,
    root_type, classification, is_bank_or_cash, is_reconciliation,
    currency, is_system_account, is_active, opening_balance
)
SELECT DISTINCT ON (g.tenant_id, g.company_id)
    g.tenant_id,
    g.company_id,
    g.id,
    '1025',
    'Cheques in Hand / PDC Receivable',
    'पछिको मितिको चेक (प्राप्त)',
    'ASSET',
    'OTHER_CURRENT_ASSET',
    FALSE,
    TRUE,
    'NPR',
    TRUE,
    TRUE,
    0.0000
FROM account_groups g
WHERE g.root_type = 'ASSET'
ORDER BY g.tenant_id, g.company_id, CASE WHEN g.code = '1100' THEN 0 ELSE 1 END, g.id
ON CONFLICT (tenant_id, company_id, code) DO NOTHING;

-- 3. Idempotently seed 2015 (PDC Payable / Post-Dated Cheques Issued) per existing COA company
INSERT INTO accounts (
    tenant_id, company_id, account_group_id, code, name, name_nepali,
    root_type, classification, is_bank_or_cash, is_reconciliation,
    currency, is_system_account, is_active, opening_balance
)
SELECT DISTINCT ON (g.tenant_id, g.company_id)
    g.tenant_id,
    g.company_id,
    g.id,
    '2015',
    'PDC Payable / Post-Dated Cheques Issued',
    'पछिको मितिको चेक (भुक्तानी)',
    'LIABILITY',
    'OTHER_CURRENT_LIABILITY',
    FALSE,
    TRUE,
    'NPR',
    TRUE,
    TRUE,
    0.0000
FROM account_groups g
WHERE g.root_type = 'LIABILITY'
ORDER BY g.tenant_id, g.company_id, CASE WHEN g.code = '2100' THEN 0 ELSE 1 END, g.id
ON CONFLICT (tenant_id, company_id, code) DO NOTHING;

-- 4. Backfill company_finance_configs defaults where null
UPDATE company_finance_configs cfg
SET default_pdc_receivable_account_id = a.id
FROM accounts a
WHERE a.tenant_id = cfg.tenant_id
  AND a.company_id = cfg.company_id
  AND a.code = '1025'
  AND cfg.default_pdc_receivable_account_id IS NULL;

UPDATE company_finance_configs cfg
SET default_pdc_payable_account_id = a.id
FROM accounts a
WHERE a.tenant_id = cfg.tenant_id
  AND a.company_id = cfg.company_id
  AND a.code = '2015'
  AND cfg.default_pdc_payable_account_id IS NULL;

-- 5. Centralized Post-Dated Cheques (PDC) Register
CREATE TABLE IF NOT EXISTS pdc_cheques (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    fiscal_year_id BIGINT,
    direction VARCHAR(20) NOT NULL CHECK (direction IN ('RECEIVED', 'ISSUED')),
    source_type VARCHAR(30) NOT NULL CHECK (source_type IN ('CUSTOMER_RECEIPT', 'SUPPLIER_PAYMENT', 'STANDALONE')),
    source_id BIGINT,
    cheque_number VARCHAR(100) NOT NULL,
    cheque_date DATE NOT NULL,
    drawer_bank_name VARCHAR(150),
    bank_branch VARCHAR(150),
    party_type VARCHAR(20) NOT NULL CHECK (party_type IN ('CUSTOMER', 'SUPPLIER', 'OTHER')),
    party_id BIGINT,
    party_name VARCHAR(255) NOT NULL,
    deposit_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    amount NUMERIC(18,2) NOT NULL CHECK (amount > 0),
    bounce_charges NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'DEPOSITED', 'CLEARED', 'BOUNCED', 'CANCELLED')),
    deposited_at TIMESTAMP WITH TIME ZONE,
    cleared_at TIMESTAMP WITH TIME ZONE,
    bounced_at TIMESTAMP WITH TIME ZONE,
    bounce_reason VARCHAR(500),
    remarks TEXT,
    pdc_voucher_id BIGINT REFERENCES journal_vouchers(id) ON DELETE RESTRICT,
    clearing_voucher_id BIGINT REFERENCES journal_vouchers(id) ON DELETE RESTRICT,
    bounce_voucher_id BIGINT REFERENCES journal_vouchers(id) ON DELETE RESTRICT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_pdc_cheques_scope_status_date
    ON pdc_cheques (tenant_id, company_id, branch_id, status, cheque_date);

CREATE UNIQUE INDEX IF NOT EXISTS uq_pdc_cheques_source
    ON pdc_cheques (tenant_id, company_id, source_type, source_id)
    WHERE source_id IS NOT NULL;

-- 6. Extend customer_receipts & supplier_payments status constraints to include DEPOSITED
ALTER TABLE customer_receipts DROP CONSTRAINT IF EXISTS chk_customer_receipts_status;
ALTER TABLE customer_receipts ADD CONSTRAINT chk_customer_receipts_status
    CHECK (status IN ('POSTED', 'PENDING_CLEARANCE', 'DEPOSITED', 'BOUNCED', 'CANCELLED'));

ALTER TABLE supplier_payments DROP CONSTRAINT IF EXISTS chk_supplier_payments_status;
ALTER TABLE supplier_payments ADD CONSTRAINT chk_supplier_payments_status
    CHECK (status IN ('POSTED', 'PENDING_CLEARANCE', 'DEPOSITED', 'BOUNCED', 'CANCELLED'));
