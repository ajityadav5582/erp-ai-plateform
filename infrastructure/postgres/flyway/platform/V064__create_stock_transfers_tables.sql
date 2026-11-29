-- V064: Inter-Warehouse / Branch Stock Transfer (गोदाम स्थानान्तरण)
-- Supports formal document workflow: DRAFT -> DISPATCHED (Source OUT) -> RECEIVED (Destination IN) -> CANCELLED

CREATE TABLE IF NOT EXISTS stock_transfers (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    transfer_number VARCHAR(64) NOT NULL,
    transfer_date DATE NOT NULL,
    source_warehouse_id BIGINT NOT NULL,
    destination_warehouse_id BIGINT NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    dispatched_at TIMESTAMP WITH TIME ZONE,
    dispatched_by VARCHAR(100),
    received_at TIMESTAMP WITH TIME ZONE,
    received_by VARCHAR(100),
    cancelled_at TIMESTAMP WITH TIME ZONE,
    cancelled_by VARCHAR(100),
    cancellation_reason TEXT,
    vehicle_number VARCHAR(64),
    driver_name VARCHAR(100),
    driver_phone VARCHAR(32),
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_stock_transfers_number UNIQUE (tenant_id, company_id, transfer_number),
    CONSTRAINT chk_stock_transfers_different_wh CHECK (source_warehouse_id <> destination_warehouse_id)
);

CREATE INDEX IF NOT EXISTS idx_stock_transfers_scope ON stock_transfers(tenant_id, company_id);
CREATE INDEX IF NOT EXISTS idx_stock_transfers_source ON stock_transfers(tenant_id, company_id, source_warehouse_id);
CREATE INDEX IF NOT EXISTS idx_stock_transfers_dest ON stock_transfers(tenant_id, company_id, destination_warehouse_id);
CREATE INDEX IF NOT EXISTS idx_stock_transfers_status ON stock_transfers(tenant_id, company_id, status);

CREATE TABLE IF NOT EXISTS stock_transfer_lines (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    stock_transfer_id BIGINT NOT NULL REFERENCES stock_transfers(id) ON DELETE CASCADE,
    line_number INT NOT NULL,
    item_id BIGINT NOT NULL,
    uom_id BIGINT,
    uom_code VARCHAR(32) NOT NULL,
    requested_quantity NUMERIC(19,6) NOT NULL,
    dispatched_quantity NUMERIC(19,6),
    received_quantity NUMERIC(19,6),
    unit_cost NUMERIC(19,4),
    notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_stock_transfer_lines_line UNIQUE (tenant_id, company_id, stock_transfer_id, line_number)
);

CREATE INDEX IF NOT EXISTS idx_stock_transfer_lines_scope ON stock_transfer_lines(tenant_id, company_id);
CREATE INDEX IF NOT EXISTS idx_stock_transfer_lines_item ON stock_transfer_lines(tenant_id, company_id, item_id);

