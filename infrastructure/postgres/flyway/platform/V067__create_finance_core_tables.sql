-- ============================================================================
-- V067: Finance & Accounting Core Schema (NAS/NFRS & Nepal Accounting Standard)
-- Implements Double-Entry General Ledger, Chart of Accounts (COA),
-- Journal Vouchers (गोश्वारा भौचर), and Company Accounting Configurations.
-- ============================================================================

-- 1. Account Groups (Tree structure for Balance Sheet & P&L classification)
CREATE TABLE IF NOT EXISTS account_groups (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(100) NOT NULL,
    name_nepali VARCHAR(150),
    root_type VARCHAR(20) NOT NULL CHECK (root_type IN ('ASSET', 'LIABILITY', 'EQUITY', 'REVENUE', 'EXPENSE')),
    parent_id BIGINT REFERENCES account_groups(id) ON DELETE RESTRICT,
    display_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_account_groups_code UNIQUE (tenant_id, company_id, code)
);

CREATE INDEX IF NOT EXISTS idx_account_groups_scope ON account_groups (tenant_id, company_id);
CREATE INDEX IF NOT EXISTS idx_account_groups_parent ON account_groups (tenant_id, company_id, parent_id);
CREATE INDEX IF NOT EXISTS idx_account_groups_root ON account_groups (tenant_id, company_id, root_type);

-- 2. Accounts (Leaf Account Heads in Chart of Accounts)
CREATE TABLE IF NOT EXISTS accounts (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    account_group_id BIGINT NOT NULL REFERENCES account_groups(id) ON DELETE RESTRICT,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(150) NOT NULL,
    name_nepali VARCHAR(200),
    root_type VARCHAR(20) NOT NULL CHECK (root_type IN ('ASSET', 'LIABILITY', 'EQUITY', 'REVENUE', 'EXPENSE')),
    is_bank_or_cash BOOLEAN NOT NULL DEFAULT false,
    is_reconciliation BOOLEAN NOT NULL DEFAULT false,
    currency VARCHAR(3) NOT NULL DEFAULT 'NPR',
    is_system_account BOOLEAN NOT NULL DEFAULT false,
    is_active BOOLEAN NOT NULL DEFAULT true,
    opening_balance NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_accounts_code UNIQUE (tenant_id, company_id, code)
);

CREATE INDEX IF NOT EXISTS idx_accounts_scope ON accounts (tenant_id, company_id);
CREATE INDEX IF NOT EXISTS idx_accounts_group ON accounts (tenant_id, company_id, account_group_id);
CREATE INDEX IF NOT EXISTS idx_accounts_root ON accounts (tenant_id, company_id, root_type);
CREATE INDEX IF NOT EXISTS idx_accounts_bank_cash ON accounts (tenant_id, company_id, is_bank_or_cash);

-- 3. Company Finance Configurations (Default account mappings for automated posting)
CREATE TABLE IF NOT EXISTS company_finance_configs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    default_cash_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_bank_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_receivable_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_payable_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_sales_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_cogs_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_inventory_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_vat_output_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_vat_input_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    default_retained_earnings_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT,
    auto_post_sales_invoices BOOLEAN NOT NULL DEFAULT true,
    auto_post_customer_receipts BOOLEAN NOT NULL DEFAULT true,
    auto_post_supplier_payments BOOLEAN NOT NULL DEFAULT true,
    auto_post_pos_sales BOOLEAN NOT NULL DEFAULT true,
    auto_post_stock_adjustments BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_company_finance_config UNIQUE (tenant_id, company_id)
);

-- 4. Journal Vouchers (गोश्वारा भौचर - Double Entry Header)
CREATE TABLE IF NOT EXISTS journal_vouchers (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    voucher_number VARCHAR(60) NOT NULL,
    voucher_type VARCHAR(20) NOT NULL CHECK (voucher_type IN ('JOURNAL', 'PAYMENT', 'RECEIPT', 'CONTRA')),
    voucher_date DATE NOT NULL,
    voucher_date_np VARCHAR(20) NOT NULL,
    fiscal_year_id BIGINT,
    branch_id BIGINT,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'POSTED', 'CANCELLED')),
    total_debit NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    total_credit NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    narration TEXT NOT NULL,
    source_module VARCHAR(30) NOT NULL DEFAULT 'MANUAL',
    source_reference VARCHAR(100),
    posted_at TIMESTAMP WITH TIME ZONE,
    posted_by VARCHAR(100),
    cancelled_at TIMESTAMP WITH TIME ZONE,
    cancelled_by VARCHAR(100),
    cancellation_reason TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_journal_vouchers_number UNIQUE (tenant_id, company_id, voucher_number)
);

CREATE INDEX IF NOT EXISTS idx_journal_vouchers_scope ON journal_vouchers (tenant_id, company_id);
CREATE INDEX IF NOT EXISTS idx_journal_vouchers_date ON journal_vouchers (tenant_id, company_id, voucher_date);
CREATE INDEX IF NOT EXISTS idx_journal_vouchers_status ON journal_vouchers (tenant_id, company_id, status);
CREATE INDEX IF NOT EXISTS idx_journal_vouchers_fiscal ON journal_vouchers (tenant_id, company_id, fiscal_year_id);
CREATE INDEX IF NOT EXISTS idx_journal_vouchers_source ON journal_vouchers (tenant_id, company_id, source_module, source_reference);

-- 5. Journal Voucher Lines (Double Entry Line Items)
CREATE TABLE IF NOT EXISTS journal_voucher_lines (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    journal_voucher_id BIGINT NOT NULL REFERENCES journal_vouchers(id) ON DELETE CASCADE,
    line_number INT NOT NULL,
    account_id BIGINT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
    debit_amount NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    credit_amount NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    subledger_type VARCHAR(30) NOT NULL DEFAULT 'NONE' CHECK (subledger_type IN ('NONE', 'CUSTOMER', 'SUPPLIER', 'BANK', 'EMPLOYEE')),
    subledger_id BIGINT,
    subledger_name VARCHAR(255),
    narration VARCHAR(500),
    reference_no VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_journal_voucher_lines_line UNIQUE (tenant_id, company_id, journal_voucher_id, line_number)
);

-- Indices for high performance ledger queries
CREATE INDEX IF NOT EXISTS idx_jvl_account_search ON journal_voucher_lines (tenant_id, company_id, account_id);
CREATE INDEX IF NOT EXISTS idx_jvl_voucher ON journal_voucher_lines (tenant_id, company_id, journal_voucher_id);
CREATE INDEX IF NOT EXISTS idx_jvl_subledger ON journal_voucher_lines (tenant_id, company_id, subledger_type, subledger_id);

