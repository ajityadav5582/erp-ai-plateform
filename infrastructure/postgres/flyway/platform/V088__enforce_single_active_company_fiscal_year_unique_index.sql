-- V088: Enforce at database level that each (tenant_id, company_id) has at most
-- one active fiscal year. Follows V087 which cleans up any legacy multi-active rows.
CREATE UNIQUE INDEX IF NOT EXISTS uk_company_fiscal_years_single_active
    ON company_fiscal_years (tenant_id, company_id)
    WHERE is_active = true;
