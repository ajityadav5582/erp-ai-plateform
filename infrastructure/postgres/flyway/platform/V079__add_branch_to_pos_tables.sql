-- Migration: V079
-- Description: Add branch_id column to pos_tables for multi-branch restaurant table scoping

ALTER TABLE pos_tables ADD COLUMN IF NOT EXISTS branch_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_pos_tables_tenant_company_branch ON pos_tables (tenant_id, company_id, branch_id);

