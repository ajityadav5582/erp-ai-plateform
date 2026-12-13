-- Migration: V083
-- Description: Strengthen Branch <-> Warehouse <-> POS Register <-> POS Session relational links.

-- 1. Backfill any legacy pos_registers missing branch_id from their warehouse's branch,
--    or from the company's head-office / earliest active branch.
UPDATE pos_registers pr
SET branch_id = COALESCE(
        (SELECT w.branch_id FROM warehouses w
         WHERE w.id = pr.warehouse_id AND w.tenant_id = pr.tenant_id AND w.company_id = pr.company_id),
        (SELECT b.id FROM branches b
         WHERE b.tenant_id = pr.tenant_id AND b.company_id = pr.company_id
         ORDER BY b.is_head_office DESC, b.id ASC
         LIMIT 1)
    )
WHERE pr.branch_id IS NULL;

UPDATE pos_registers pr
SET branch_name = COALESCE(
        pr.branch_name,
        (SELECT b.branch_name FROM branches b
         WHERE b.id = pr.branch_id AND b.tenant_id = pr.tenant_id AND b.company_id = pr.company_id)
    )
WHERE pr.branch_id IS NOT NULL AND (pr.branch_name IS NULL OR pr.branch_name = '');

CREATE INDEX IF NOT EXISTS idx_pos_registers_tenant_company_warehouse_status
    ON pos_registers (tenant_id, company_id, warehouse_id, status);

-- 2. Add branch_id directly onto pos_sessions for direct branch isolation and reporting,
--    and backfill from the owning pos_register.
ALTER TABLE pos_sessions ADD COLUMN IF NOT EXISTS branch_id BIGINT;

UPDATE pos_sessions ps
SET branch_id = (
    SELECT pr.branch_id
    FROM pos_registers pr
    WHERE pr.id = ps.register_id
      AND pr.tenant_id = ps.tenant_id
      AND pr.company_id = ps.company_id
)
WHERE ps.branch_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_pos_sessions_tenant_company_branch
    ON pos_sessions (tenant_id, company_id, branch_id, opened_at DESC);
