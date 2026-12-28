-- V111__create_vat_returns_table.sql
-- Stores company-level monthly VAT return filings (Schedule 10) for Nepal IRD compliance.
-- Deliberately excludes branch_id because VAT returns are filed once per legal entity / PAN per BS month.

CREATE TABLE IF NOT EXISTS public.vat_returns (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id),
    fiscal_year_id BIGINT NOT NULL,
    bs_year INT NOT NULL,
    bs_month INT NOT NULL CHECK (bs_month BETWEEN 1 AND 12),
    period_start_date DATE NOT NULL,
    period_end_date DATE NOT NULL,
    submission_number VARCHAR(100) NOT NULL,
    filed_date DATE NOT NULL,
    output_vat NUMERIC(18,2) NOT NULL DEFAULT 0,
    input_vat NUMERIC(18,2) NOT NULL DEFAULT 0,
    net_vat_payable NUMERIC(18,2) NOT NULL DEFAULT 0,
    notes TEXT,
    filed_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_vat_returns_company_bs_period UNIQUE (tenant_id, company_id, bs_year, bs_month)
);

CREATE INDEX IF NOT EXISTS idx_vat_returns_company_fy_period
    ON public.vat_returns (tenant_id, company_id, fiscal_year_id, bs_year DESC, bs_month DESC);
