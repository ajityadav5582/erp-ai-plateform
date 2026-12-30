-- V120__create_loan_year_end_accruals.sql
-- Tracks year-end accrued interest (last day of Ashadh) and 1 Shrawan auto-reversal vouchers
-- per (tenant_id, company_id, loan_id, fiscal_year_id) so year-end booking is idempotent and auditable.

CREATE TABLE IF NOT EXISTS public.loan_year_end_accruals (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    fiscal_year_id BIGINT NOT NULL,
    loan_id BIGINT NOT NULL REFERENCES public.loans(id),
    from_date DATE NOT NULL,
    to_date DATE NOT NULL,
    days_accrued BIGINT NOT NULL,
    principal_base NUMERIC(19,2) NOT NULL,
    annual_interest_rate NUMERIC(8,4) NOT NULL,
    accrued_amount NUMERIC(19,2) NOT NULL,
    accrual_voucher_id BIGINT,
    reversal_voucher_id BIGINT,
    reversal_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'BOOKED' CHECK (status IN ('BOOKED')),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(255) NOT NULL,
    updated_by VARCHAR(255),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_loan_year_end_accrual_scope UNIQUE (tenant_id, company_id, loan_id, fiscal_year_id)
);

CREATE INDEX IF NOT EXISTS idx_loan_year_end_accruals_scope_fy
    ON public.loan_year_end_accruals (tenant_id, company_id, fiscal_year_id);
