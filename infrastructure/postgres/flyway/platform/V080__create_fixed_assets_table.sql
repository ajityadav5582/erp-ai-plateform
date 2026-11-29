-- Migration: V080
-- Description: Fixed Asset Register & Nepal Tax Depreciation (Schedule 2 diminishing balance / WDV pools A-E)

CREATE TABLE IF NOT EXISTS fixed_assets (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    asset_code VARCHAR(50) NOT NULL,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    depreciation_pool VARCHAR(10) NOT NULL,
    purchase_date DATE NOT NULL,
    purchase_date_np VARCHAR(20),
    placed_in_service_date DATE,
    placed_in_service_date_np VARCHAR(20),
    original_cost NUMERIC(19,4) NOT NULL,
    salvage_value NUMERIC(19,4) NOT NULL DEFAULT 0,
    opening_wdv NUMERIC(19,4) NOT NULL,
    current_wdv NUMERIC(19,4) NOT NULL,
    accumulated_depreciation NUMERIC(19,4) NOT NULL DEFAULT 0,
    depreciation_rate NUMERIC(7,4) NOT NULL,
    useful_life_years INTEGER,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    disposal_date DATE,
    disposal_proceeds NUMERIC(19,4),
    disposal_notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_fa_pool CHECK (depreciation_pool IN ('BLOCK_A','BLOCK_B','BLOCK_C','BLOCK_D','BLOCK_E')),
    CONSTRAINT chk_fa_status CHECK (status IN ('ACTIVE','DISPOSED','WRITTEN_OFF'))
);

CREATE INDEX IF NOT EXISTS idx_fixed_assets_tenant_company ON fixed_assets (tenant_id, company_id);
CREATE INDEX IF NOT EXISTS idx_fixed_assets_pool ON fixed_assets (tenant_id, company_id, depreciation_pool);
CREATE INDEX IF NOT EXISTS idx_fixed_assets_branch ON fixed_assets (tenant_id, company_id, branch_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_fixed_assets_code ON fixed_assets (tenant_id, company_id, asset_code);

