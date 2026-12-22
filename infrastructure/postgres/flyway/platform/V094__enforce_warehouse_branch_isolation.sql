-- Migration: V094
-- Description: Ensure warehouses.branch_id exists, backfill WH-MAIN to Head Office (HO),
--              and align branch default_warehouse_id references.

ALTER TABLE warehouses ADD COLUMN IF NOT EXISTS branch_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_warehouses_branch
    ON warehouses (tenant_id, company_id, branch_id);

-- Backfill existing WH-MAIN warehouses missing branch_id to the company's Head Office (HO) branch.
UPDATE warehouses w
SET branch_id = (
    SELECT b.id
    FROM branches b
    WHERE b.tenant_id = w.tenant_id
      AND b.company_id = w.company_id
    ORDER BY (CASE WHEN b.branch_code = 'HO' THEN 0 ELSE 1 END), b.is_head_office DESC, b.id ASC
    LIMIT 1
)
WHERE w.code = 'WH-MAIN'
  AND w.branch_id IS NULL
  AND EXISTS (
      SELECT 1
      FROM branches b
      WHERE b.tenant_id = w.tenant_id
        AND b.company_id = w.company_id
  );

-- Ensure Head Office branch points to WH-MAIN as its default warehouse if none is set yet.
UPDATE branches b
SET default_warehouse_id = (
    SELECT w.id
    FROM warehouses w
    WHERE w.tenant_id = b.tenant_id
      AND w.company_id = b.company_id
      AND w.branch_id = b.id
      AND w.code = 'WH-MAIN'
    LIMIT 1
)
WHERE b.default_warehouse_id IS NULL
  AND (b.branch_code = 'HO' OR b.is_head_office = TRUE);
