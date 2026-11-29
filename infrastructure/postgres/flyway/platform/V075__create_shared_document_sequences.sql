-- =============================================================================
-- Migration V075: Create shared document_sequences table
-- Resolves Hibernate schema-validation requirement in inventory and other services
-- =============================================================================

-- Rename colliding constraint on procurement_document_sequences if present
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM pg_constraint 
        WHERE conname = 'uk_document_sequences_scope' 
          AND conrelid = 'procurement_document_sequences'::regclass
    ) THEN
        ALTER TABLE procurement_document_sequences 
        RENAME CONSTRAINT uk_document_sequences_scope TO uk_procurement_document_sequences_scope;
    END IF;
END $$;

-- Create the platform shared document_sequences table
CREATE TABLE IF NOT EXISTS document_sequences (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    document_type VARCHAR(40) NOT NULL,
    period_key VARCHAR(20) NOT NULL,
    current_value BIGINT NOT NULL DEFAULT 0,
    last_allocated_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_document_sequences_scope UNIQUE (tenant_id, company_id, document_type, period_key)
);

CREATE INDEX IF NOT EXISTS idx_document_sequences_scope 
ON document_sequences (tenant_id, company_id, document_type);

