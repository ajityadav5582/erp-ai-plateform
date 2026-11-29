-- V54: Add missing audit columns to tax_rates table
-- TaxRate entity extends TenantScopedEntity, which inherits AuditableEntity requiring created_by and updated_by.

ALTER TABLE IF EXISTS tax_rates
    ADD COLUMN IF NOT EXISTS created_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by VARCHAR(100);

