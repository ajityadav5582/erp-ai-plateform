-- V082: Add branch_id to pos_kitchen_orders for explicit KOT branch ownership

ALTER TABLE pos_kitchen_orders ADD COLUMN IF NOT EXISTS branch_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_pos_kitchen_orders_tenant_company_branch
    ON pos_kitchen_orders (tenant_id, company_id, branch_id);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_pos_kitchen_orders_branch'
    ) THEN
        ALTER TABLE pos_kitchen_orders
            ADD CONSTRAINT fk_pos_kitchen_orders_branch
            FOREIGN KEY (branch_id) REFERENCES branches(id);
    END IF;
END $$;
