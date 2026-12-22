-- V095: Ensure fiscal_audit_logs exists (for fresh resets before R__fiscal_audit_logs runs)
-- and add branch_id attribution for branch-isolated audit trail queries.
CREATE TABLE IF NOT EXISTS fiscal_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    action_type VARCHAR(100) NOT NULL,
    entity_name VARCHAR(100) NOT NULL,
    entity_id VARCHAR(100) NOT NULL,
    user_id BIGINT,
    user_name VARCHAR(255),
    details_json TEXT,
    ip_address VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

DO $$
BEGIN
    IF to_regclass('public.fiscal_audit_logs') IS NOT NULL THEN
        ALTER TABLE fiscal_audit_logs
            ADD COLUMN IF NOT EXISTS branch_id BIGINT;

        CREATE INDEX IF NOT EXISTS idx_fiscal_audit_logs_company_branch_created
            ON fiscal_audit_logs (company_id, branch_id, created_at DESC);

        -- Backfill reprint audit logs from their originating POS transactions when missing branch_id.
        IF to_regclass('public.pos_transactions') IS NOT NULL THEN
            UPDATE fiscal_audit_logs l
            SET branch_id = pt.branch_id
            FROM pos_transactions pt
            WHERE l.branch_id IS NULL
              AND UPPER(l.entity_name) IN ('POS_TRANSACTION', 'POSTRANSACTION')
              AND l.entity_id ~ '^[0-9]+$'
              AND pt.id = CAST(l.entity_id AS BIGINT)
              AND pt.company_id = l.company_id
              AND pt.branch_id IS NOT NULL;
        END IF;
    END IF;
END $$;
