-- V119__create_loans_tables.sql
-- Business Loans & Borrowings sub-domain inside business:finance.
-- Supports multi-tenant, company-, branch-, and fiscal-year-scoped term loans (EMI),
-- hire purchase, interest-only loans, and overdrafts.

CREATE TABLE IF NOT EXISTS public.loans (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    fiscal_year_id BIGINT,
    loan_number VARCHAR(40) NOT NULL,
    lender_type VARCHAR(20) NOT NULL CHECK (lender_type IN ('BANK', 'BFI', 'PERSON', 'COMPANY', 'OWNER')),
    lender_name VARCHAR(200) NOT NULL,
    lender_pan VARCHAR(30),
    loan_type VARCHAR(30) NOT NULL CHECK (loan_type IN ('TERM_EMI', 'HIRE_PURCHASE', 'INTEREST_ONLY', 'OVERDRAFT')),
    disbursement_mode VARCHAR(30) NOT NULL CHECK (disbursement_mode IN ('BANK_CASH', 'OPENING_BALANCE', 'STRAIGHT_TO_SUPPLIER')),
    ledger_account_id BIGINT,
    linked_purchase_bill_id BIGINT,
    principal_amount NUMERIC(19,2) NOT NULL,
    outstanding_principal NUMERIC(19,2) NOT NULL,
    sanctioned_limit NUMERIC(19,2),
    processing_fee NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    base_rate NUMERIC(8,4) NOT NULL DEFAULT 0.0000,
    premium_rate NUMERIC(8,4) NOT NULL DEFAULT 0.0000,
    annual_interest_rate NUMERIC(8,4) NOT NULL,
    tenure_months INTEGER NOT NULL DEFAULT 0,
    instalments_paid_opening INTEGER NOT NULL DEFAULT 0,
    disbursement_date DATE NOT NULL,
    first_due_date DATE,
    emi_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    withhold_tds_on_interest BOOLEAN NOT NULL DEFAULT FALSE,
    tds_rate NUMERIC(6,2) NOT NULL DEFAULT 0.00,
    currency_code VARCHAR(10) NOT NULL DEFAULT 'NPR',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CLOSED')),
    notes VARCHAR(1000),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(255) NOT NULL,
    updated_by VARCHAR(255),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_loans_tenant_company_number UNIQUE (tenant_id, company_id, loan_number)
);

CREATE TABLE IF NOT EXISTS public.loan_rate_history (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    fiscal_year_id BIGINT,
    loan_id BIGINT NOT NULL REFERENCES public.loans(id),
    effective_date DATE NOT NULL,
    base_rate NUMERIC(8,4) NOT NULL DEFAULT 0.0000,
    premium_rate NUMERIC(8,4) NOT NULL DEFAULT 0.0000,
    annual_interest_rate NUMERIC(8,4) NOT NULL,
    recalculated_emi NUMERIC(19,2),
    reason VARCHAR(300),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(255) NOT NULL,
    updated_by VARCHAR(255),
    version INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS public.loan_payments (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    fiscal_year_id BIGINT,
    loan_id BIGINT NOT NULL REFERENCES public.loans(id),
    payment_number VARCHAR(40) NOT NULL,
    payment_type VARCHAR(30) NOT NULL CHECK (payment_type IN ('INSTALMENT', 'EXTRA_REPAYMENT', 'INTEREST_ADDED')),
    payment_date DATE NOT NULL,
    principal_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    interest_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    penal_charges NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    tds_amount NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    net_amount_paid NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    bank_account_id BIGINT,
    bank_reference VARCHAR(100),
    voucher_id BIGINT,
    tds_deposited BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'POSTED' CHECK (status IN ('POSTED', 'CANCELLED')),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(255) NOT NULL,
    updated_by VARCHAR(255),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_loan_payments_tenant_company_number UNIQUE (tenant_id, company_id, payment_number)
);

CREATE INDEX IF NOT EXISTS idx_loans_scope_status
    ON public.loans (tenant_id, company_id, branch_id, status);

CREATE INDEX IF NOT EXISTS idx_loan_payments_scope_date
    ON public.loan_payments (tenant_id, company_id, loan_id, payment_date);

CREATE INDEX IF NOT EXISTS idx_loan_rate_history_scope_loan
    ON public.loan_rate_history (tenant_id, company_id, loan_id, effective_date);
