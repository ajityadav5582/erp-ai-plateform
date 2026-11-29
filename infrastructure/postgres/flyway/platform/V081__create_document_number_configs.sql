-- Configurable document-number format per (tenant, company, document type, branch).
-- Allows companies to override prefix, width, separator and reset policy without
-- a code change. Falls back to built-in defaults when no row exists.

CREATE TABLE IF NOT EXISTS document_number_configs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    document_type VARCHAR(40) NOT NULL,
    prefix VARCHAR(20) NOT NULL,
    suffix VARCHAR(20),
    width INTEGER NOT NULL DEFAULT 6,
    separator VARCHAR(5) NOT NULL DEFAULT '-',
    reset_policy VARCHAR(20) NOT NULL DEFAULT 'YEARLY',
    start_value BIGINT NOT NULL DEFAULT 0,
    current_value BIGINT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_document_number_configs_scope UNIQUE (tenant_id, company_id, branch_id, document_type)
);

CREATE INDEX IF NOT EXISTS idx_document_number_configs_scope
    ON document_number_configs (tenant_id, company_id, document_type);

-- Allocation audit log: one row per allocated number.
CREATE TABLE IF NOT EXISTS document_number_allocations (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    document_type VARCHAR(40) NOT NULL,
    period_key VARCHAR(40) NOT NULL,
    allocated_value BIGINT NOT NULL,
    formatted_number VARCHAR(80) NOT NULL,
    allocated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    allocated_by VARCHAR(100),
    document_id BIGINT,
    idempotency_key VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_document_number_allocations_scope
    ON document_number_allocations (tenant_id, company_id, document_type, period_key);

CREATE UNIQUE INDEX IF NOT EXISTS uk_document_number_allocations_idempotency
    ON document_number_allocations (tenant_id, company_id, document_type, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
