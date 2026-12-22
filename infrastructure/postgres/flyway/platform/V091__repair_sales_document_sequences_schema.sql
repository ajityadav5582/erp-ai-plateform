-- Repair sales document sequence schemas created before the V040 alignment migration.
-- V040 used CREATE TABLE IF NOT EXISTS, which does not add columns or constraints
-- when an older sales_document_sequences table is already present.
ALTER TABLE sales_document_sequences ADD COLUMN IF NOT EXISTS tenant_id BIGINT;
ALTER TABLE sales_document_sequences ADD COLUMN IF NOT EXISTS company_id BIGINT;
ALTER TABLE sales_document_sequences ADD COLUMN IF NOT EXISTS document_type VARCHAR(40);
ALTER TABLE sales_document_sequences ADD COLUMN IF NOT EXISTS period_key VARCHAR(20);
ALTER TABLE sales_document_sequences ADD COLUMN IF NOT EXISTS current_value BIGINT NOT NULL DEFAULT 0;
ALTER TABLE sales_document_sequences ADD COLUMN IF NOT EXISTS last_allocated_at TIMESTAMP WITH TIME ZONE;

-- Required by SalesDocumentSequenceRepository.allocateNext ON CONFLICT scope.
CREATE UNIQUE INDEX IF NOT EXISTS uk_sales_document_sequences_scope
    ON sales_document_sequences (tenant_id, company_id, document_type, period_key);
CREATE INDEX IF NOT EXISTS idx_sales_document_sequences_scope
    ON sales_document_sequences (tenant_id, company_id, document_type);
