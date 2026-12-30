-- V121__extend_fixed_assets_and_depreciation_runs.sql
-- Extends fixed_assets (V080) with purchase source, linking, book depreciation config,
-- COA account links, and audit columns, and creates fixed_asset_depreciation_runs.

ALTER TABLE public.fixed_assets
    ADD COLUMN IF NOT EXISTS purchase_source VARCHAR(32) NOT NULL DEFAULT 'OPENING_BALANCE',
    ADD COLUMN IF NOT EXISTS linked_purchase_bill_id BIGINT NULL,
    ADD COLUMN IF NOT EXISTS linked_loan_id BIGINT NULL,
    ADD COLUMN IF NOT EXISTS book_depreciation_method VARCHAR(16) NOT NULL DEFAULT 'WDV',
    ADD COLUMN IF NOT EXISTS book_depreciation_rate NUMERIC(5,2) NULL,
    ADD COLUMN IF NOT EXISTS salvage_value NUMERIC(19,4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS in_use_date DATE NULL,
    ADD COLUMN IF NOT EXISTS asset_account_id BIGINT NULL,
    ADD COLUMN IF NOT EXISTS accumulated_dep_account_id BIGINT NULL,
    ADD COLUMN IF NOT EXISTS created_by VARCHAR(255) NULL,
    ADD COLUMN IF NOT EXISTS updated_by VARCHAR(255) NULL;

UPDATE public.fixed_assets
SET in_use_date = COALESCE(placed_in_service_date, purchase_date)
WHERE in_use_date IS NULL;

CREATE TABLE IF NOT EXISTS public.fixed_asset_depreciation_runs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT NULL,
    fiscal_year_id BIGINT NOT NULL,
    fiscal_year_code VARCHAR(32) NULL,
    asset_id BIGINT NOT NULL REFERENCES public.fixed_assets(id),
    period_end_date DATE NOT NULL,
    depreciation_amount NUMERIC(19,4) NOT NULL,
    opening_wdv NUMERIC(19,4) NOT NULL,
    closing_wdv NUMERIC(19,4) NOT NULL,
    voucher_id BIGINT NULL,
    voucher_number VARCHAR(40) NULL,
    reversal_voucher_id BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'POSTED' CHECK (status IN ('POSTED', 'REVERSED')),
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255) NULL,
    version INTEGER NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_fixed_asset_dep_runs_posted
    ON public.fixed_asset_depreciation_runs (tenant_id, company_id, asset_id, fiscal_year_id)
    WHERE status = 'POSTED';

CREATE INDEX IF NOT EXISTS idx_fixed_asset_dep_runs_scope_fy
    ON public.fixed_asset_depreciation_runs (tenant_id, company_id, fiscal_year_id, status);
