-- Migration: V086
-- Description: Add composite indexes on POS core and hospitality tables for branch-scoped analytics, intraday trends, CBMS backlog counts, and session/kitchen monitoring.

CREATE INDEX IF NOT EXISTS idx_pos_tx_analytics_scope_date
    ON pos_transactions (tenant_id, company_id, branch_id, status, transaction_date);

CREATE INDEX IF NOT EXISTS idx_pos_tx_analytics_completed_at
    ON pos_transactions (tenant_id, company_id, branch_id, status, completed_at);

CREATE INDEX IF NOT EXISTS idx_pos_tx_analytics_cbms_branch
    ON pos_transactions (tenant_id, company_id, branch_id, cbms_synced, status);

CREATE INDEX IF NOT EXISTS idx_pos_txl_analytics_item
    ON pos_transaction_lines (tenant_id, company_id, pos_transaction_id, item_id);

CREATE INDEX IF NOT EXISTS idx_pos_sessions_analytics_scope
    ON pos_sessions (tenant_id, company_id, branch_id, status, opened_at DESC);

CREATE INDEX IF NOT EXISTS idx_pos_kitchen_analytics_scope
    ON pos_kitchen_orders (tenant_id, company_id, branch_id, status, fired_at);

CREATE INDEX IF NOT EXISTS idx_pos_ts_analytics_scope
    ON pos_table_sessions (tenant_id, company_id, status, opened_at);
