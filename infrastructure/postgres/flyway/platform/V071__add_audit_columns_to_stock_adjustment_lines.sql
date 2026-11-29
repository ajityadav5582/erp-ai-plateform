-- ============================================================================
-- V071: Add missing audit columns to stock_adjustment_lines
-- Aligns database schema with TenantScopedEntity (AuditableEntity)
-- ============================================================================

ALTER TABLE stock_adjustment_lines 
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS created_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by VARCHAR(100);

