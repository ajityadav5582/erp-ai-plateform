-- ============================================================================
-- V062: Stock Adjustments & Shrinkage / Damage Tracking
-- Supports physical inventory adjustments, cycle count reconciliations,
-- damaged goods write-offs, expiry disposals, and stock take gains/losses.
-- ============================================================================

CREATE TABLE IF NOT EXISTS stock_adjustments (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    adjustment_number VARCHAR(40) NOT NULL,
    warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
    adjustment_date DATE NOT NULL,
    reason VARCHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    total_cost NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    notes TEXT,
    posted_at TIMESTAMP,
    posted_by VARCHAR(100),
    cancelled_at TIMESTAMP,
    cancelled_by VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_stock_adjustments_number UNIQUE (tenant_id, company_id, adjustment_number)
);

CREATE INDEX IF NOT EXISTS idx_stock_adj_tenant_company 
    ON stock_adjustments (tenant_id, company_id);

CREATE INDEX IF NOT EXISTS idx_stock_adj_warehouse 
    ON stock_adjustments (tenant_id, company_id, warehouse_id, adjustment_date);

CREATE INDEX IF NOT EXISTS idx_stock_adj_status 
    ON stock_adjustments (tenant_id, company_id, status);

CREATE TABLE IF NOT EXISTS stock_adjustment_lines (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    stock_adjustment_id BIGINT NOT NULL REFERENCES stock_adjustments(id) ON DELETE CASCADE,
    item_id BIGINT NOT NULL REFERENCES items(id),
    unit_id BIGINT NOT NULL REFERENCES inventory_units(id),
    adjustment_type VARCHAR(20) NOT NULL,
    quantity NUMERIC(19,4) NOT NULL,
    unit_cost NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    line_total NUMERIC(19,4) NOT NULL DEFAULT 0.0000,
    notes VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_sal_tenant_company_adj 
    ON stock_adjustment_lines (tenant_id, company_id, stock_adjustment_id);

CREATE INDEX IF NOT EXISTS idx_sal_tenant_company_item 
    ON stock_adjustment_lines (tenant_id, company_id, item_id);

